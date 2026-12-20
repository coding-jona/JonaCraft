package io.github.codingjona.jonacraft.wildlife;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import static io.github.codingjona.jonacraft.wildlife.WolfCadence.*;
import static io.github.codingjona.jonacraft.wildlife.WolfCadence.Tier.*;

public final class WolfCadenceSelfTest {
    private static int checks;
    public static void main(String[] args) {
        check(classify(NEAR,true,14*14)==ACTIVE);
        check(classify(NEAR,true,15*15)==NEAR);
        check(classify(ACTIVE,true,18*18)==ACTIVE);
        check(classify(ACTIVE,true,19*19)==NEAR);
        check(classify(FAR,true,46*46)==NEAR);
        check(classify(FAR,true,47*47)==FAR);
        check(classify(NEAR,true,50*50)==NEAR);
        check(classify(NEAR,true,51*51)==FAR);
        check(classify(FAR,true,98*98)==FAR);
        check(classify(FAR,true,99*99)==SUMMARY);
        check(classify(SUMMARY,true,94*94)==FAR);
        check(classify(SUMMARY,true,95*95)==SUMMARY);
        check(classify(SUMMARY,true,15*15)==NEAR);
        check(classify(SUMMARY,true,0)==ACTIVE);
        check(classify(ACTIVE,true,10000)==SUMMARY);
        check(classify(ACTIVE,false,0)==SUMMARY);
        check(classify(ACTIVE,true,Double.POSITIVE_INFINITY)==SUMMARY);
        reject(()->classify(ACTIVE,true,-1));
        reject(()->classify(ACTIVE,true,Double.NaN));

        Random random=new Random(764201);
        for(Tier tier:new Tier[]{ACTIVE,NEAR,FAR}){
            int[] slots=new int[tier.interval()];
            for(int i=0;i<1000;i++){
                UUID id=new UUID(random.nextLong(),random.nextLong());
                int offset=phase(id,tier);
                slots[offset]++;
                check(offset>=0 && offset<tier.interval());
                long last=-1;int count=0;
                for(int t=0;t<3*tier.interval();t++){
                    if(ordinaryDue(tier,id,t,last)){
                        check(!ordinaryDue(tier,id,t,t));
                        last=t;count++;
                    }
                }
                check(count==3);
                check(!ordinaryDue(SUMMARY,id,0,-1));
                check(ordinaryDue(tier,id,Long.MAX_VALUE,-1)==(Long.MAX_VALUE%tier.interval()==offset));
            }
            for(int count:slots) check(count>0);
        }
        UUID id=new UUID(1,2);
        reject(()->ordinaryDue(ACTIVE,id,-1,-1));
        reject(()->ordinaryDue(ACTIVE,id,1,2));
        reject(()->phase(id,SUMMARY));
        var quota=PathQuota.empty();
        check(!claim(quota,id,SUMMARY,0).admitted());
        for(int tick=0;tick<10_000;tick++){
            Set<UUID> seen=new HashSet<>();
            for(int j=0;j<20;j++){
                UUID animal=new UUID(0,j);
                var result=claim(quota,animal,ACTIVE,tick);
                quota=result.quota();
                check(result.admitted()==(j<MAX_PATHS_PER_TICK));
                if(result.admitted()) seen.add(animal);
                check(!claim(quota,animal,ACTIVE,tick).admitted());
                check(quota.used()==seen.size() && quota.claimed().equals(seen));
            }
        }
        var previous=quota;
        reject(()->claim(previous,id,ACTIVE,0));
        check(claim(previous,id,FAR,100_000).quota().used()==1);
        Set<UUID> mutable=new HashSet<>(); mutable.add(id);
        var copied=new PathQuota(10,mutable);
        mutable.clear();
        check(copied.used()==1);
        reject(()->new PathQuota(-1,Set.of(id)));
        System.out.println("WolfCadenceSelfTest passed: "+checks+" checks (pure cadence and path quota, not gameplay)");
    }
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Cadence check "+checks);}
    private static void reject(Runnable command){try{command.run();}catch(IllegalArgumentException ex){checks++;return;}throw new AssertionError("Expected invalid cadence rejection");}
}
