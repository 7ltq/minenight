package de.minenight.allinone;

import java.util.ArrayList;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class MineNightMessages {
    private static final Component PREFIX=MiniMessage.miniMessage().deserialize("<bold><gradient:#4B63C4:#91B2FF>MineNight</gradient></bold> <#8298C4>» </#8298C4>");
    private static final Pattern OLD=Pattern.compile("(?i)^(?:\\s*(?:\\[\\s*MineNight(?:\\s+Votes)?\\s*\\]\\s*(?:»\\s*)?|MineNight(?:\\s+Votes)?\\s*»\\s*))+");
    private static final LegacyComponentSerializer LEGACY=LegacyComponentSerializer.builder().character('§').hexColors().useUnusualXRepeatedCharacterHexFormat().build();
    private MineNightMessages(){}
    public static Component format(String message){return format(LegacyComponentSerializer.legacySection().deserialize(message));}
    public static Component format(Component message){
        var match=OLD.matcher(PlainTextComponentSerializer.plainText().serialize(message));
        Component body=match.find()?trim(message,new int[]{match.end()}):message;
        return Component.empty().append(PREFIX).append(Component.empty().color(TextColor.color(0xB7C7E8)).append(body));
    }
    public static Component death(String victim, String killer) {
        Component body = Component.text(victim, TextColor.color(0xFFFFFF));
        if (killer == null) return format(body.append(Component.text(" died.")));
        return format(body.append(Component.text(" was killed by "))
                .append(Component.text(killer, TextColor.color(0xFFFFFF))).append(Component.text(".")));
    }
    public static String legacy(String message){return LEGACY.serialize(format(message));}
    private static Component trim(Component original,int[] remaining){
        if(remaining[0]==0)return original;
        Component part=original;
        if(part instanceof TextComponent text){
            int count=Math.min(remaining[0],text.content().length());
            remaining[0]-=count;part=text.content(text.content().substring(count));
        }
        if(!part.children().isEmpty()){
            var children=new ArrayList<Component>();
            for(Component child:part.children())children.add(remaining[0]>0?trim(child,remaining):child);
            part=part.children(children);
        }
        return part;
    }
}
