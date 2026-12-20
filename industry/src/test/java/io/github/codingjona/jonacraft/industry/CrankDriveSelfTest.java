package io.github.codingjona.jonacraft.industry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import static io.github.codingjona.jonacraft.industry.CrankDrive.*;

public final class CrankDriveSelfTest {
    private static int checks;
    public static void main(String[] args) {
        State drive = State.empty();
        var stroke = crank(drive, 0);
        check(stroke.generatedWork() == 8);
        drive = stroke.state();
        check(crank(drive, 0).generatedWork() == 0);
        check(crank(drive, 3).generatedWork() == 0);
        var fullMill = new MechanicalMill.State(64, 0, 0, true);
        var ports = List.of(new Port(8, true, fullMill), new Port(3, false, fullMill),
                new Port(5, true, fullMill));
        var disconnected = tick(drive, 0, false, ports);
        check(disconnected.acceptedWork() == 0 && disconnected.state().storedWork() == 8);
        check(tick(disconnected.state(), 0, true, ports).acceptedWork() == 0);
        var first = tick(disconnected.state(), 1, true, ports);
        check(first.deliveries().equals(List.of(new Delivery(5, 8, 0))));
        check(first.state().storedWork() == 0);
        check(first.ports().getFirst().key() == 3 && first.ports().getFirst().mill().equals(fullMill));
        drive = crank(first.state(), 4).state();
        var second = tick(drive, 4, true, first.ports());
        check(second.deliveries().equals(List.of(new Delivery(8, 8, 0))));
        var third = tick(crank(second.state(), 8).state(), 8, true, second.ports());
        check(third.deliveries().equals(List.of(new Delivery(5, 8, 0))));
        var partial = tick(crank(State.empty(), 0).state(), 0, true,
                List.of(new Port(0,true,new MechanicalMill.State(1,63,39,true)), new Port(1,true,fullMill)));
        check(partial.deliveries().equals(List.of(new Delivery(0,1,1), new Delivery(1,7,0))));
        check(partial.acceptedWork() == 8);
        var removedCursor = tick(crank(new State(0,-1,-1,5),0).state(),0,true,
                List.of(new Port(8,true,fullMill), new Port(1,true,fullMill)));
        check(removedCursor.deliveries().equals(List.of(new Delivery(8,8,0))));
        var blocked = tick(crank(State.empty(),0).state(),0,true,
                List.of(new Port(1,true,new MechanicalMill.State(64,64,0,true)),
                        new Port(2,true,MechanicalMill.enabled(fullMill,false)),
                        new Port(3,false,fullMill), new Port(4,true,MechanicalMill.State.empty())));
        check(blocked.acceptedWork()==0 && blocked.state().storedWork()==8);
        check(blocked.deliveries().isEmpty());
        try { blocked.ports().clear(); throw new AssertionError("Mutable output"); }
        catch (UnsupportedOperationException ex) { checks++; }

        check(tick(partial.state(), 0, true, partial.ports()).deliveries().isEmpty());
        check(tick(new State(20,-1,-1,-1), 900_000, true, List.of()).state().storedWork() == 20);
        for (int i=0; i<10; i++) drive=crank(drive, 12L+4L*i).state();
        check(drive.storedWork() == BUFFER_CAPACITY);
        check(crank(drive, 100).generatedWork() == 0);

        State encoded = new State(2, 42, 43, 7);
        byte[] bytes = encode(encoded);
        check(decode(bytes).equals(encoded));
        check(Arrays.equals(encode(decode(bytes)),bytes));
        for(int i=0;i<bytes.length;i++){byte[] cut=Arrays.copyOf(bytes,i); reject(()->decode(cut));}
        reject(()->decode(Arrays.copyOf(bytes, bytes.length+1)));
        for(int index:new int[]{0,7,8}){byte[] corrupt=bytes.clone();corrupt[index]=(byte)255;reject(()->decode(corrupt));}
        reject(()->new State(41,0,0,0));
        reject(()->new State(0,-2,0,0));
        reject(()->new Port(-1,true,fullMill));
        reject(()->tick(encoded,42,true,ports));
        reject(()->crank(encoded,41));
        reject(()->tick(State.empty(),0,true,List.of(ports.getFirst(),ports.getFirst())));
        reject(()->tick(State.empty(),0,true,Collections.nCopies(MAX_PORTS+1,ports.getFirst())));

        // Saturated 20-port drive: deterministic cyclic allocation, no starvation even with input order changes.
        List<Port> many = new ArrayList<>();
        for(int i=0;i<20;i++) many.add(new Port(i,true,fullMill));
        State current=State.empty();
        Random random = new Random(764201);
        for(int i=0;i<200;i++){
            long time=4L*i;
            current=crank(current,time).state();
            List<Port> shuffled=new ArrayList<>(many);
            Collections.shuffle(shuffled,random);
            var step=tick(current,time,true,shuffled);
            check(step.equals(tick(current,time,true,many)));
            check(step.deliveries().getFirst().portKey()==i%20);
            current=step.state();many=step.ports();
        }

        // Randomized bounded work and inventory conservation across 50,000 ticks,
        // varying load, disabled source, shuffle, no-op/duplicate ticks and codec round trips.
        long generated=0,accepted=0,itemsIn=0,itemsOut=0;
        current=State.empty(); many=new ArrayList<>();
        for(int i=0;i<8;i++){many.add(new Port(i,true,fullMill)); itemsIn+=64;}
        for(int t=0;t<50_000;t++){
            List<Port> inputs=new ArrayList<>();
            for(Port port:many){
                var mill=port.mill();
                var input=MechanicalMill.insert(mill,random.nextInt(3));
                var output=MechanicalMill.extractOutput(input.state(),random.nextInt(3));
                itemsIn+=input.moved();itemsOut+=output.moved();
                inputs.add(new Port(port.key(),random.nextBoolean(),output.state()));
            }
            if(random.nextBoolean()){
                var add=crank(current,t);
                generated+=add.generatedWork();current=add.state();
                check(crank(current,t).generatedWork()==0 || current.storedWork()==BUFFER_CAPACITY);
            }
            if(t%13==0) current=decode(encode(current));
            Collections.shuffle(inputs,random);
            var step=tick(current,t,random.nextBoolean(),inputs);
            accepted+=step.acceptedWork();
            check(step.acceptedWork()<=8 && step.acceptedWork()<=current.storedWork());
            check(step.deliveries().stream().mapToInt(Delivery::acceptedWork).sum()==step.acceptedWork());
            check(step.state().storedWork()+accepted==generated);
            current=step.state();many=step.ports();
            long inventory=0,progress=0,finished=itemsOut;
            for(Port p:many){inventory+=p.mill().input()+p.mill().output();progress+=p.mill().progress();finished+=p.mill().output();}
            check(inventory+itemsOut==itemsIn);
            check(accepted==finished*MechanicalMill.WORK_PER_RECIPE+progress);
            check(tick(current,t,true,many).acceptedWork()==0);
        }
        System.out.println("CrankDriveSelfTest passed: "+checks+" checks (pure one-source drive, not gameplay)");
    }
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Drive check "+checks);}
    private static void reject(Runnable command){try{command.run();}catch(IllegalArgumentException ex){checks++;return;}throw new AssertionError("Expected invalid drive rejection");}
}
