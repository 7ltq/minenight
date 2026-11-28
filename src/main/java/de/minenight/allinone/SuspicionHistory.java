package de.minenight.allinone;

import java.util.*;

final class SuspicionHistory {
    static final long WINDOW=600_000L;
    private static final int MAX_PLAYERS=1024,MAX_CHECKS=64;
    record Key(String engine,String check){}
    record Signal(long time,int vl,boolean reliable){}
    record Check(String engine,String check,int flags,int reliable,int peak,long last){}
    record Entry(UUID player,int score,int reliable,int windows,long last,List<Check> checks){}
    private final Map<UUID,Map<Key,ArrayDeque<Signal>>> players=new HashMap<>();

    void record(UUID id,String engine,String check,int vl,boolean reliable,long now){
        if(id==null||id.equals(new UUID(0,0))||vl<=0||engine==null||check==null||engine.length()>64||check.length()>128)return;
        if(!players.containsKey(id)&&players.size()>=MAX_PLAYERS)return;
        var checks=players.computeIfAbsent(id,ignored->new HashMap<>());
        Key key=new Key(engine,check);
        if(!checks.containsKey(key)&&checks.size()>=MAX_CHECKS)return;
        var flags=checks.computeIfAbsent(key,ignored->new ArrayDeque<>());
        while(!flags.isEmpty()&&now-flags.peekFirst().time()>=WINDOW)flags.removeFirst();
        Signal previous=flags.peekLast();
        if(previous!=null&&now-previous.time()<1000L){
            if(vl>previous.vl()||reliable&&!previous.reliable()){
                flags.removeLast();
                flags.addLast(new Signal(previous.time(),Math.max(vl,previous.vl()),reliable||previous.reliable()));
            }
            return;
        }
        if(flags.size()>=600)flags.removeFirst();
        flags.addLast(new Signal(now,vl,reliable));
    }

    void prune(long now){
        players.values().removeIf(checks->{
            checks.values().removeIf(flags->{
                while(!flags.isEmpty()&&now-flags.peekFirst().time()>=WINDOW)flags.removeFirst();
                return flags.isEmpty();
            });
            return checks.isEmpty();
        });
    }

    Entry entry(UUID id,long now){
        var signals=players.get(id);
        if(signals==null)return new Entry(id,0,0,0,0,List.of());
        List<Check> checks=new ArrayList<>();
        Set<Long> reliableWindows=new HashSet<>(),allWindows=new HashSet<>();
        long last=0;
        for(var e:signals.entrySet()){
            int count=0,reliable=0,peak=0;long recent=0;
            for(Signal signal:e.getValue()){
                if(now-signal.time()>=WINDOW)continue;
                count++;if(signal.reliable()){reliable++;reliableWindows.add(signal.time()/1000);}
                allWindows.add(signal.time()/1000);
                peak=Math.max(peak,signal.vl());recent=Math.max(recent,signal.time());
            }
            if(count==0)continue;
            last=Math.max(last,recent);
            checks.add(new Check(e.getKey().engine(),e.getKey().check(),count,reliable,peak,recent));
        }
        checks.sort(Comparator.comparingInt(Check::reliable).reversed().thenComparing(Comparator.comparingInt(Check::flags).reversed()).thenComparing(Check::engine).thenComparing(Check::check));
        int strong=reliableWindows.size(),windows=allWindows.size();
        int score=strong*3+Math.min(10,windows-strong);
        return new Entry(id,score,strong,windows,last,List.copyOf(checks));
    }

    boolean suspicious(Entry entry){return entry.reliable()>=3||entry.windows()>=5;}
    void clear(){players.clear();}
}
