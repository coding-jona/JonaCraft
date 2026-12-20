package io.github.codingjona.jonacraft.industry;

import java.util.Arrays;
import java.util.Random;
import static io.github.codingjona.jonacraft.industry.MechanicalMill.*;

public final class MillSelfTest {
    private static int checks;
    private static final Rotation POWER = new Rotation(true, 4, 2, 8);
    public static void main(String[] args) {
        var full = insert(State.empty(), Integer.MAX_VALUE);
        check(full.moved() == CAPACITY);
        State state = full.state();
        check(tick(state, new Rotation(false, 4, 2, 8)).status() == Status.DISCONNECTED);
        check(tick(state, new Rotation(true, 0, 10, 8)).status() == Status.INCOMPATIBLE_ROTATION);
        check(tick(state, new Rotation(true, 17, 100, 8)).acceptedWork() == 0);
        check(tick(state, new Rotation(true, 1, 1, 100)).acceptedWork() == 0);
        check(tick(state, new Rotation(true, 1, 2, 100)).acceptedWork() == 2);
        check(tick(state, new Rotation(true, 4, 2, 0)).status() == Status.NO_WORK);
        check(tick(enabled(state,false), POWER).status() == Status.DISABLED);
        check(tick(State.empty(), POWER).status() == Status.NO_INPUT);
        for (int i=0;i<4;i++) {
            var step = tick(state, POWER);
            state = step.state();
            check(step.produced()==0 && step.acceptedWork()==8 && state.input()==64 && state.output()==0);
            check(state.progress()==8*(i+1));
        }
        check(extractInput(state,64).moved()==63);
        check(extractInput(cancel(state),64).moved()==64);
        check(tick(state, new Rotation(false,4,2,8)).state().equals(state));
        state = decode(encode(state));
        var last = tick(state,POWER);
        check(last.produced()==1 && last.state().input()==63 && last.state().output()==1);
        check(last.state().progress()==0);
        var capped = tick(new State(1,63,39,true),POWER);
        check(capped.acceptedWork()==1 && capped.produced()==1 && capped.state().output()==64);
        check(tick(insert(capped.state(),1).state(),POWER).status()==Status.OUTPUT_FULL);
        check(extractOutput(capped.state(),65).moved()==64);
        check(tick(new State(1,0,0,true),new Rotation(true,16,Integer.MAX_VALUE,Integer.MAX_VALUE)).acceptedWork()==8);
        byte[] data = encode(new State(3,4,16,false));
        check(decode(data).equals(new State(3,4,16,false)));
        check(Arrays.equals(data,encode(decode(data))));
        for(int i=0;i<data.length;i++){byte[] cut=Arrays.copyOf(data,i);reject(()->decode(cut));}
        for(int index:new int[]{0,7,8,9,10,12}){byte[] corrupt=data.clone();corrupt[index]=(byte)255;reject(()->decode(corrupt));}
        reject(()->decode(Arrays.copyOf(data,data.length+1)));
        reject(()->new State(0,0,1,true));
        reject(()->new State(1,64,1,true));
        reject(()->insert(State.empty(),-1));
        reject(()->new Rotation(true,-1,0,0));

        Random random = new Random(764201);
        long in=0,out=0,produced=0,work=0,discarded=0;
        state=State.empty();
        for(int i=0;i<100_000;i++){
            int count=random.nextInt(80);
            switch(random.nextInt(8)){
                case 0 -> {var transfer=insert(state,count);state=transfer.state();in+=transfer.moved();}
                case 1 -> {var transfer=extractInput(state,count);state=transfer.state();in-=transfer.moved();}
                case 2 -> {var transfer=extractOutput(state,count);state=transfer.state();out+=transfer.moved();}
                case 3 -> state=decode(encode(state));
                case 4 -> state=enabled(state,random.nextBoolean());
                case 5 -> {discarded+=state.progress();state=cancel(state);}
                default -> {
                    var offer=new Rotation(random.nextBoolean(),random.nextInt(20),random.nextInt(40),count);
                    var step=tick(state,offer);
                    check(step.acceptedWork()<=offer.offeredWork() && step.acceptedWork()<=MAX_WORK_PER_TICK);
                    state=step.state();work+=step.acceptedWork();produced+=step.produced();
                }
            }
            check(in-produced==state.input());
            check(produced-out==state.output());
            check(work==produced*WORK_PER_RECIPE+discarded+state.progress());
        }
        System.out.println("MillSelfTest passed: "+checks+" checks (pure state transitions, not gameplay)");
    }
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Mill check "+checks);}
    private static void reject(Runnable command){try{command.run();}catch(IllegalArgumentException ex){checks++;return;}throw new AssertionError("Expected invalid state rejection");}
}
