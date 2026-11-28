package de.minenight.allinone;

import java.util.UUID;

public final class SuspicionHistoryTest {
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args){
        SuspicionHistory history=new SuspicionHistory();
        UUID player=UUID.randomUUID();
        long now=1_000_000L;
        for(int i=0;i<50;i++)history.record(player,"Grim","Reach",i+1,true,now);
        history.record(player,"TotemGuard","Inventory",10,true,now);
        check(history.entry(player,now).reliable()==1);
        check(!history.suspicious(history.entry(player,now)));
        history.record(player,"Grim","Reach",51,true,now+1000);
        history.record(player,"Grim","Reach",52,true,now+2000);
        check(history.suspicious(history.entry(player,now+2000)));
        UUID heuristic=UUID.randomUUID();
        for(int i=0;i<5;i++)history.record(heuristic,"TotemGuard","Heuristic",2,false,now+i*1000);
        check(history.suspicious(history.entry(heuristic,now+4000)));
        check(history.entry(heuristic,now+4000).score()<history.entry(player,now+4000).score());
        history.prune(now+SuspicionHistory.WINDOW+4001);
        check(!history.suspicious(history.entry(player,now+SuspicionHistory.WINDOW+4001)));
        check(!history.suspicious(history.entry(heuristic,now+SuspicionHistory.WINDOW+4001)));
        System.out.println("Suspicion history regression checks passed");
    }
}
