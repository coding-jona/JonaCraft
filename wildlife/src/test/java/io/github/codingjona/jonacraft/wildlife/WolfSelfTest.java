package io.github.codingjona.jonacraft.wildlife;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static io.github.codingjona.jonacraft.wildlife.WolfBrain.Action.*;

public final class WolfSelfTest {
    private static int checks;
    private static final WolfBrain.Perception SAFE = new WolfBrain.Perception(true, true, true, false, false);
    private static final WolfBrain.Perception THREAT = new WolfBrain.Perception(true, true, true, true, true);
    private static final WolfBrain.Perception NONE = new WolfBrain.Perception(false, false, false, false, false);

    private WolfSelfTest() {}
    public static void main(String[] args) throws Exception {
        decisions();
        memories();
        persistence();
        fuzz();
        System.out.println("WolfSelfTest: " + checks + " checks passed");
    }

    private static void decisions() {
        WolfBrain.State hungry = WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(700, 200, 300, 0), 0), 0, SAFE);
        check(hungry.action() == FORAGE, "hungry safe wolf forages");
        WolfBrain.State thirsty = WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(500, 800, 300, 0), 0), 0, SAFE);
        check(thirsty.action() == DRINK, "thirst overrides hunger");
        check(WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(800, 800, 300, 0), 0), 0, SAFE).action() == DRINK, "stable tie");
        check(WolfBrain.decide(hungry, 1, THREAT).action() == FLEE, "threat overrides immediate needs");
        WolfBrain.State fear = WolfBrain.decide(hungry, 1, THREAT);
        check(WolfBrain.decide(fear, 100, SAFE).action() == FLEE, "fear persists briefly");
        check(WolfBrain.decide(fear, 221, SAFE).action() == FLEE, "bounded fear decay");
        check(WolfBrain.decide(WolfBrain.decide(fear, 221, SAFE), 241, SAFE).action() == FORAGE, "fear recovery");
        check(WolfBrain.decide(thirsty, 20, NONE).action() == IDLE, "no feasible target");
        WolfBrain.State blocked = WolfBrain.failed(thirsty, DRINK, thirsty.actionRevision());
        check(blocked.action() == IDLE && blocked.needs().equals(thirsty.needs()), "failed interaction consumes nothing");
        WolfBrain.State forage = WolfBrain.decide(blocked, 1, SAFE);
        check(forage.action() == FORAGE, "other action during cooldown");
        WolfBrain.State secondBlocked = WolfBrain.failed(forage, FORAGE, forage.actionRevision());
        check(WolfBrain.decide(secondBlocked, 2, SAFE).action() == REST, "independent backoff");
        check(WolfBrain.decide(secondBlocked, 80, SAFE).action() == DRINK, "finite retry");
        WolfBrain.State vanished = WolfBrain.decide(thirsty, 1, new WolfBrain.Perception(true,false,true,false,false));
        check(vanished.action() == FORAGE && vanished.waterRetryAt() == 81, "vanished target backoff");
        WolfBrain.State expired = WolfBrain.decide(thirsty, 240, SAFE);
        check(expired.action() == FORAGE && expired.waterRetryAt() == 320, "timeout backoff");
        WolfBrain.State drank = WolfBrain.completed(thirsty, DRINK, thirsty.actionRevision());
        check(drank.action() == IDLE && drank.needs().thirst() == 150, "validated drinking completion");
        check(WolfBrain.completed(drank, DRINK, thirsty.actionRevision()).equals(drank), "duplicate callback rejected");
        WolfBrain.State sameAgain = WolfBrain.decide(WolfBrain.completed(
            WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(0,1000,0,0),0),0,SAFE),
            DRINK,1), 0, SAFE);
        check(sameAgain.action() == DRINK && sameAgain.actionRevision() == 3, "new action revision");
        check(WolfBrain.completed(sameAgain, DRINK, 1).equals(sameAgain), "same action stale callback rejected");
        WolfBrain.State rest = WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(100,100,900,0),0),0,SAFE);
        check(rest.action() == REST && WolfBrain.completed(rest,REST,rest.actionRevision()).needs().fatigue() == 450, "rest recovery");
        WolfBrain.State close = WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(510,500,0,0),0),0,SAFE);
        check(WolfBrain.decide(close, 200, SAFE).action() == FORAGE, "hysteresis prevents minor switch");
        check(WolfBrain.decide(WolfBrain.start(new WolfBrain.Needs(0,0,0,0),0),Long.MAX_VALUE,NONE)
            .needs().hunger() <= 20, "bounded catch-up with huge gap");
        expect(IllegalArgumentException.class, () -> WolfBrain.decide(hungry, -1, SAFE));
        expect(IllegalArgumentException.class, () -> new WolfBrain.Needs(1001,0,0,0));
    }

    private static WolfMemory.Entry food(int x, long tick, int confidence) {
        return new WolfMemory.Entry(new WolfMemory.Key(WolfMemory.Kind.FOOD,
            new WolfMemory.Location("minecraft:overworld", x, 64, -x), null), tick, confidence, 0);
    }

    private static void memories() {
        WolfMemory.Book book = WolfMemory.Book.empty();
        for (int i = 1; i <= 80; i++) book = book.remember(food(i, i, 500), 80);
        check(book.entries().size() == 32, "location cap");
        check(book.entries().stream().noneMatch(entry -> entry.key().equals(food(1,1,1).key())), "oldest evicted");
        check(book.entries().stream().anyMatch(entry -> entry.key().equals(food(80,80,500).key())), "latest retained");
        WolfMemory.Book beforeWeak = book;
        check(beforeWeak.remember(food(999,80,1),80).equals(beforeWeak), "weak incoming may be evicted");
        WolfMemory.Book newer = book.remember(food(80,90,900),90);
        check(newer.remember(food(80,85,1000),90).equals(newer), "older async record ignored");
        check(newer.locations(WolfMemory.Kind.FOOD,"minecraft:the_nether",90).isEmpty(), "dimension local hints");
        check(newer.locations(WolfMemory.Kind.FOOD,"minecraft:overworld",90).getFirst().confidence() == 900, "strongest hint first");
        check(newer.prune(1_200_100).entries().isEmpty(), "location decay");
        UUID player = new UUID(0,1);
        WolfMemory.Book trusted = newer.interacted(player, true, 100);
        check(trusted.entries().stream().filter(entry -> entry.key().kind() == WolfMemory.Kind.PLAYER).findFirst().orElseThrow().trust()==50, "positive trust");
        check(trusted.interacted(player,true,110).equals(trusted), "positive cooldown");
        WolfMemory.Book damaged = trusted.interacted(player,false,110);
        check(damaged.entries().stream().filter(entry -> entry.key().kind()==WolfMemory.Kind.PLAYER).findFirst().orElseThrow().trust()==-50, "negative trust");
        for (int i=2;i<=40;i++) damaged = damaged.interacted(new UUID(0,i),true,200);
        check(damaged.entries().size() == 48, "separate player cap");
        check(damaged.entries().stream().filter(entry -> entry.key().kind()==WolfMemory.Kind.PLAYER).allMatch(entry -> entry.key().location()==null), "no player location tracking");
        expect(IllegalArgumentException.class, () -> beforeWeak.remember(food(99,101,500),100));
        expect(IllegalArgumentException.class, () -> new WolfMemory.Book(List.of(food(1,1,1),food(1,1,1))));
        expect(IllegalArgumentException.class, () -> new WolfMemory.Location("../invalid",0,0,0));
    }

    private static void persistence() throws Exception {
        WolfMemory.Book book = WolfMemory.Book.empty().remember(food(-20,100,700),100)
            .interacted(new UUID(18,-42),true,100);
        var snapshot = new WolfPersistence.Snapshot(new UUID(7,8),new WolfBrain.Needs(1,1000,200,30),book);
        byte[] encoded = WolfPersistence.encode(snapshot);
        check(WolfPersistence.decode(encoded,100).equals(snapshot), "durable state round trip");
        check(Arrays.equals(encoded,WolfPersistence.encode(WolfPersistence.decode(encoded,100))), "deterministic bytes");
        for(int i=0;i<encoded.length;i++) {
            byte[] truncated = Arrays.copyOf(encoded,i);
            expect(IOException.class, () -> WolfPersistence.decode(truncated,100));
        }
        byte[] version = encoded.clone(); version[7]=2;
        expect(IOException.class, () -> WolfPersistence.decode(version,100));
        byte[] badNeed = encoded.clone(); badNeed[24]=(byte)255;
        expect(IOException.class, () -> WolfPersistence.decode(badNeed,100));
        byte[] badKind = encoded.clone(); badKind[33]=99;
        expect(IOException.class, () -> WolfPersistence.decode(badKind,100));
        expect(IOException.class, () -> WolfPersistence.decode(encoded,99));
        expect(IOException.class, () -> WolfPersistence.decode(Arrays.copyOf(encoded,encoded.length+1),100));
        expect(IOException.class, () -> WolfPersistence.decode(new byte[WolfPersistence.MAX_BYTES+1],100));
        check(WolfBrain.start(WolfPersistence.decode(encoded,100).needs(),100).action()==IDLE,"reload cancels active action");
    }

    private static void fuzz() {
        Random random = new Random(764201);
        WolfBrain.State a = WolfBrain.start(new WolfBrain.Needs(500,500,500,0),0);
        WolfBrain.State b = a;
        long tick = 0;
        for(int i=0;i<100_000;i++) {
            tick += random.nextInt(61);
            var view = new WolfBrain.Perception(random.nextBoolean(),random.nextBoolean(),random.nextBoolean(),random.nextInt(10)==0,random.nextBoolean());
            a = WolfBrain.decide(a,tick,view); b = WolfBrain.decide(b,tick,view);
            check(a.equals(b),"deterministic state");
            check(!view.immediateThreat() || a.action()==FLEE,"threat priority");
            switch(random.nextInt(3)) {
                case 0 -> { a=WolfBrain.completed(a,a.action(),a.actionRevision()); b=WolfBrain.completed(b,b.action(),b.actionRevision()); }
                case 1 -> { a=WolfBrain.failed(a,a.action(),a.actionRevision()); b=WolfBrain.failed(b,b.action(),b.actionRevision()); }
                default -> { }
            }
            check(a.equals(b),"deterministic callback");
        }
    }

    private static void check(boolean yes, String message) {
        checks++;
        if(!yes) throw new AssertionError(message);
    }
    private static void expect(Class<? extends Throwable> type, Throwing operation) {
        checks++;
        try { operation.run(); } catch(Throwable ex) {
            if(type.isInstance(ex)) return;
            throw new AssertionError("wrong exception",ex);
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }
    @FunctionalInterface private interface Throwing { void run() throws Exception; }
}
