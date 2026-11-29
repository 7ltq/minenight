package de.minenight.moderation;

import io.papermc.paper.command.brigadier.BasicCommand;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.util.Collection;
import java.util.List;

final class ModerationCommands {
    private ModerationCommands(){}
    static void register(MineNightModeration module){
        module.core().getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,event->{
            for(String name:List.of("ban","mnban","mute","unban","unmute","banlist","altlookup")){
                String action=name.equals("mnban")?"ban":name;
                event.registrar().register(name,"MineNight moderation",List.of(),new BasicCommand(){
                    @Override public String permission(){return "minenight.moderation.staff";}
                    @Override public void execute(CommandSourceStack source,String[] args){
                        module.executeModeration(source.getSender(),action,args);
                    }
                    @Override public Collection<String> suggest(CommandSourceStack source,String[] args){
                        if(args.length==0)args=new String[]{""};
                        return module.suggestions(source.getSender(),action,args);
                    }
                });
            }
        });
    }
}
