package de.minenight.tab;

import java.util.*;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

final class TextTabLayout {
    private final Map<UUID,Set<UUID>> unlisted=new HashMap<>();
    private static final int ROWS=20,MAX=80;

    Component render(Player viewer,List<Player> ordered,Map<UUID,Component> names,boolean fixed){
        Set<UUID> owned=unlisted.computeIfAbsent(viewer.getUniqueId(),id->new HashSet<>());
        List<Component> visible=new ArrayList<>();
        for(Player target:ordered){
            UUID id=target.getUniqueId();
            if(!viewer.canSee(target))continue;
            if(!viewer.isListed(target)&&!owned.contains(id))continue;
            if(viewer.isListed(target)){
                viewer.unlistPlayer(target);
                if(viewer.isListed(target))continue;
                owned.add(id);
            }
            if(visible.size()<MAX)visible.add(names.getOrDefault(id,Component.text(target.getName())));
        }
        int columns=fixed?4:Math.max(1,(visible.size()+ROWS-1)/ROWS);
        int rows=fixed?ROWS:Math.max(1,Math.min(ROWS,visible.size()));
        int[] widths=new int[columns];
        Arrays.fill(widths,fixed?72:48);
        for(int col=0;col<columns;col++)for(int row=0;row<rows;row++){
            int slot=col*rows+row;
            if(slot<visible.size())widths[col]=Math.max(widths[col],width(visible.get(slot)));
        }
        Component result=Component.empty();
        for(int row=0;row<rows;row++){
            if(row>0)result=result.append(Component.newline());
            for(int col=0;col<columns;col++){
                int slot=col*rows+row;
                Component entry=slot<visible.size()?visible.get(slot):Component.empty();
                result=result.append(entry).append(spaces(Math.max(0,widths[col]-width(entry))+(col==columns-1?0:12)));
            }
        }
        return result;
    }
    private static Component spaces(int pixels){
        int count=(pixels+2)/4;
        return Component.text(" ".repeat(Math.max(0,count))).decoration(TextDecoration.BOLD,false);
    }
    private static int width(Component c){
        String text=PlainTextComponentSerializer.plainText().serialize(c);
        int width=0;
        for(int cp:text.codePoints().toArray()){
            if(cp==' ')width+=4;
            else if("il!.,:;|'".indexOf(cp)>=0)width+=2;
            else if("[]tI".indexOf(cp)>=0)width+=4;
            else if("fk<>".indexOf(cp)>=0)width+=5;
            else width+=6;
        }
        return width;
    }
    void forget(Player viewer){
        restore(viewer);
        UUID id=viewer.getUniqueId();
        for(Set<UUID> targets:unlisted.values())targets.remove(id);
    }
    void restore(Player viewer){
        Set<UUID> ids=unlisted.remove(viewer.getUniqueId());
        if(ids==null)return;
        for(UUID id:ids){
            Player target=Bukkit.getPlayer(id);
            if(target!=null&&viewer.canSee(target)&&!viewer.isListed(target))viewer.listPlayer(target);
        }
    }
    void close(){
        for(Player viewer:Bukkit.getOnlinePlayers())restore(viewer);
        unlisted.clear();
    }
}
