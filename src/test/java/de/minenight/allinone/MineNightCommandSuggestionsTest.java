package de.minenight.allinone;

import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;

public final class MineNightCommandSuggestionsTest {
    private static final class Example implements TabExecutor {
        @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args){return true;}
        @Override public List<String> onTabComplete(CommandSender sender,Command command,String alias,String[] args){
            return switch(args.length){
                case 1 -> List.of("ExamplePlayer");
                case 2 -> List.of("cheating","macros");
                case 3 -> List.of("7d","14d","permanent");
                default -> null;
            };
        }
    }
    private static void equal(List<String> expected,List<String> actual){
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    public static void main(String[] args){
        var inherited=MineNightCommandSuggestions.preserve(null,new Example());
        equal(List.of("ExamplePlayer"),inherited.onTabComplete(null,null,"ban",new String[0]));
        equal(List.of("cheating"),inherited.onTabComplete(null,null,"ban",new String[]{"ExamplePlayer","CH"}));
        equal(List.of("7d","14d","permanent"),inherited.onTabComplete(null,null,"ban",new String[]{"ExamplePlayer","cheating",""}));
        equal(List.of(),inherited.onTabComplete(null,null,"ban",new String[]{"ExamplePlayer","cheating","7d",""}));
        var explicit=MineNightCommandSuggestions.preserve((s,c,a,v)->List.of("plains","desert"),new Example());
        equal(List.of("desert"),explicit.onTabComplete(null,null,"rtp",new String[]{"d"}));
        equal(List.of(),explicit.onTabComplete(null,null,"rtp",new String[]{"Example"}));
        var empty=MineNightCommandSuggestions.preserve(null,(s,c,a,v)->true);
        equal(List.of(),empty.onTabComplete(null,null,"regear",new String[]{""}));
        System.out.println("MineNight command completion regression checks passed");
    }
}
