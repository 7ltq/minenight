package de.minenight.allinone;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.TabCompleter;

final class MineNightCommandSuggestions {
    private MineNightCommandSuggestions(){}
    static TabCompleter preserve(TabCompleter explicit,CommandExecutor executor){
        TabCompleter original=explicit!=null?explicit:executor instanceof TabCompleter completer?completer:null;
        return (sender,command,alias,args)->{
            if(original==null)return List.of();
            String[] input=args.length==0?new String[]{""}:args;
            List<String> choices=original.onTabComplete(sender,command,alias,input);
            if(choices==null||choices.isEmpty())return List.of();
            String prefix=input[input.length-1].toLowerCase(Locale.ROOT);
            return choices.stream().filter(Objects::nonNull)
                .filter(choice->choice.toLowerCase(Locale.ROOT).startsWith(prefix))
                .distinct().toList();
        };
    }
}
