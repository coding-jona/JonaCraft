package io.github.codingjona.jonacraft.atmosphere;

import java.util.Random;
import static io.github.codingjona.jonacraft.atmosphere.SplashBudget.Profile;

public final class SplashSelfTest {
    private static int checks;
    private static final class Particle {
        boolean alive=true;
    }
    public static void main(String[] args) {
        var pool=new SplashBudget<Particle>(p->p.alive=false);
        check(!pool.hasRoom() && !pool.candidate());
        pool.profile(Profile.ULTRA);
        pool.beginTick(p->p.alive);
        for(int i=0;i<16;i++){check(pool.candidate());check(pool.track(new Particle()));}
        check(!pool.candidate());
        for(int tick=0;tick<7;tick++){
            pool.beginTick(p->p.alive);
            while(pool.candidate()) check(pool.track(new Particle()));
        }
        check(pool.active()==128 && !pool.hasRoom());
        pool.profile(Profile.PERFORMANCE);
        check(pool.active()==32 && !pool.hasRoom() && !pool.candidate());
        for(int tick=0;tick<SplashBudget.MAX_LIFETIME+1;tick++) pool.beginTick(p->p.alive);
        check(pool.active()==0);
        Particle first=new Particle();pool.track(first);pool.clear();
        check(!first.alive && pool.active()==0);
        pool.profile(Profile.BALANCED); Particle second=new Particle();pool.track(second);
        pool.profile(Profile.OFF);check(!second.alive && pool.active()==0 && !pool.track(new Particle()));
        Random random=new Random(42);
        for(int i=0;i<100_000;i++){
            if(random.nextInt(20)==0)pool.profile(Profile.values()[random.nextInt(4)]);
            if(random.nextInt(50)==0)pool.clear();
            pool.beginTick(p->p.alive);
            int candidates=0;
            while(pool.candidate()){
                candidates++;
                if(random.nextBoolean())check(pool.track(new Particle()));
            }
            check(candidates<=pool.profile().candidates);
            check(pool.active()<=pool.profile().cap);
        }
        System.out.println("SplashSelfTest passed: "+checks+" checks (pure client budget, not rendering)");
    }
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Splash check "+checks);}
}
