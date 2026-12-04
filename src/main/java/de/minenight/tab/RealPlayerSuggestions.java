package de.minenight.tab;

import com.destroystokyo.paper.event.brigadier.AsyncPlayerSendCommandsEvent;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.logging.Logger;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

final class RealPlayerSuggestions implements Listener {
    private final Field providerField;
    private final Object askServer;
    private final Logger logger;
    private final AtomicBoolean warned=new AtomicBoolean();

    RealPlayerSuggestions(Logger logger) throws ReflectiveOperationException {
        this.logger=logger;
        providerField=ArgumentCommandNode.class.getDeclaredField("customSuggestions");
        providerField.setAccessible(true);
        askServer=Class.forName("net.minecraft.commands.synchronization.SuggestionProviders").getField("ASK_SERVER").get(null);
    }

    @EventHandler(priority=EventPriority.HIGHEST)
    public void onCommands(AsyncPlayerSendCommandsEvent<?> event){
        if(!event.isAsynchronous()&&event.hasFiredAsync())return;
        try{
            Set<CommandNode<?>> seen=Collections.newSetFromMap(new IdentityHashMap<>());
            for(CommandNode<?> node:event.getCommandNode().getChildren()){
                String name=node.getName();
                if(name.equals("tp")||name.equals("teleport")||name.equals("minecraft:tp")||name.equals("minecraft:teleport"))rewrite(node,seen);
            }
        }catch(ReflectiveOperationException|RuntimeException error){
            if(warned.compareAndSet(false,true))logger.warning("MineNight teleport suggestions fallback: "+error);
        }
    }

    private void rewrite(CommandNode<?> node,Set<CommandNode<?>> seen) throws IllegalAccessException {
        if(!seen.add(node))return;
        if(node instanceof ArgumentCommandNode<?,?> argument&&argument.getCustomSuggestions()==null
                &&argument.getType().getClass().getName().equals("net.minecraft.commands.arguments.EntityArgument")){
            providerField.set(argument,askServer);
        }
        for(CommandNode<?> child:node.getChildren())rewrite(child,seen);
        if(node.getRedirect()!=null)rewrite(node.getRedirect(),seen);
    }
}
