# Wildlife wolf preview v1

Pure Java decision and durable-data prototype. This is not a Fabric mod, does not alter a Minecraft wolf, and has not run in a game. The parent design remains `docs/design/WILDLIFE.md`.

## Reversible tuning decisions

- Integer pressures 0–1000 (0 satisfied/safe, 1000 maximum). Hunger +2, thirst +3, moving fatigue +4 per 20 elapsed simulation ticks. Fear becomes 1000 on observed threat and otherwise decays by 30 per 20 ticks. Cap one decision's elapsed update at 200 ticks; never extrapolate offline survival or damage.
- Pure action selection: idle, forage, drink, rest or flee. An immediate confirmed danger or elevated fear (>=700) overrides ordinary needs. Reject unavailable targets. Idle score 250; ordinary scores are their respective need pressures; ties prefer drink, forage, then rest. Maintain a feasible existing ordinary action unless an alternative improves the score by more than 120.
- Unreachable or invalidated ordinary action: 80-tick per-type backoff. Timeout after 240 ticks. Independent cooldowns ensure two or more failing targets do not repeatedly restart one another.
- A successful, authoritative interaction reduces hunger by 500, thirst by 650 or fatigue by 450; choosing a goal, arriving, failed navigation and animation cues do not reduce needs. Each action change advances a local revision; stale/duplicate callbacks are ignored, including when a later action has the same type.
- Bounded immutable memory book: 32 total location hints (food, water, threat), plus 16 player associations with no stored player position. Confidence decays by one unit per 1,200 ticks for locations and 24,000 ticks for player associations. Evict lowest current confidence, then oldest timestamp, then stable key; reject duplicates and future timestamps. Same-tick equal-key observation order follows the authoritative adapter. A memory is only a hint, not a loaded-world query or target authorization.
- Player trust is signed -1000..1000, separate from taming. Prototype accepts only explicit valid feeding or injury events; positive increments diminish, separated by >=40 ticks from previous interaction. Harm reduces trust by 100. No claim that these balance rates are final. The future adapter must reject duplicate game events.
- Wolf payload v1 is bounded at 16 KiB, explicit magic/version/type tags, complete UUID identity/needs/memory. Invalid ranges, duplicate records, future timestamps, invalid dimension names, unknown versions/types and trailing/truncated data fail without replacement. Expired records prune on decode. Active action, revision, path, retries and transient target are not persisted; recreate idle state from current world time. Caller preserves original bytes on invalid data.
- No world, client, filesystem or networking access. No background simulation, entities, rendering, spawning, chunk tickets, or host dependencies.

## Next adapter gate

Select existing untamed wolves only in a disposable world initially. Integrate with Core-owned scheduler and per-session entity cache. Provide immutable observation snapshots at tier-specific cadence; only bounded nearby loaded-block queries and validated memory targets; no path to unloaded chunks. Limit expensive path requests globally, validate current world/session, entity UUID, action revision and target before executing any result on authoritative owning thread. Reload must cancel runtime paths and callbacks (revision alone is session-local). Complete eating/drinking/rest only after the actual validated interaction; never use these pure transitions as an item/need duplication mechanism. Preserve vanilla tamed wolf/owner, combat and breeding behavior until targeted regression tests demonstrate safety. Test actual NBT/world reload, invalid data preservation, dimension changes, animation linkage and optional optimization libraries. Measure 100-creature scene and 60-minute soak separately on reference hardware. No claims of performance, gameplay or compatibility based on this prototype.

## JVM verification

From repo root (with Java 21 JDK):
```sh
mkdir -p wildlife/build/preview-classes
javac -source 21 -target 21 -Xlint:all -d wildlife/build/preview-classes $(find wildlife/src -name '*.java')
java -cp wildlife/build/preview-classes io.github.codingjona.jonacraft.wildlife.WolfSelfTest
```
The fixed-seed suite covers deterministic action/callback behavior, emergency overrides, feasibility, independent backoffs and expiry, re-selection token rejection, bounded elapsed calculation, memory capacity/decay/eviction/trust, round-trip and malformed payloads. On 2026-12-20, Java 21.0.13.1 (compiler module invoked directly) passed 300156 checks. Packaging, Gradle CI, actual Minecraft integration and benchmarks are separate outstanding tests.

## Loaded-entity cadence and path admission (2026-12-20)
- Pure distance policy: active/near/far nominal radii 16/48/96 blocks, cadence 8/16/40 ticks, independent 2-block hysteresis at entry/exit. Unloaded entities or no eligible player become SUMMARY immediately and receive no precise decisions. Fixed per-UUID phase spreads normal decisions without shared RNG. An adapter records last executed decision tick; duplicate same-tick ordinary decisions are rejected, no catch-up on reload. Confirmed-threat callbacks may preempt ordinary decisions on loaded wolves, but must be deduplicated and never grant extra path requests.
- Immutable per-session quota covers up to 8 new path jobs per authoritative simulation tick across all wolves, maximum one per UUID; rejects summary and duplicate requests, resets on the next tick without accumulating unused credits, rejects backwards time. It is an admission primitive, not a second scheduler or a fairness guarantee: invoke only from Core's ordered fair work queue, carry rejected work forward with finite backoff and reject stale session/entity/action/target revisions. No global entity or block scan, no creature spawning, no pathfinding or entity modifications here.
- Local Java 21 WolfSelfTest 300156 and WolfCadenceSelfTest 621091 checks passed. Test coverage includes boundary hysteresis, unloaded/immediate tier changes, 1000 unique fixed-seed UUIDs per tier, phase coverage, large simulation ticks, duplicate admission, 10,000 simulated ticks with saturated quota, immutable accounting. This does not establish actual path cost, memory allocation rate, game compatibility or 100-creature FPS/MSPT. Actual adapter must profile and batch snapshots using existing Core budget and record queue age/path failures.
