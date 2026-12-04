package de.minenight.allinone;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

public final class MineNightMessagesTest {
    private static void check(boolean result,String label){if(!result)throw new AssertionError(label);}
    private static String plain(Component component){return PlainTextComponentSerializer.plainText().serialize(component);}
    private static boolean clickable(Component component,ClickEvent click){
        if(click.equals(component.clickEvent()))return true;
        return component.children().stream().anyMatch(child->clickable(child,click));
    }
    private static boolean hoverable(Component component,HoverEvent<?> hover){
        if(hover.equals(component.hoverEvent()))return true;
        return component.children().stream().anyMatch(child->hoverable(child,hover));
    }
    public static void main(String[] args){
        for(String message:new String[]{"Loaded kit 2.","§8[§9MineNight§8] §7Loaded kit 2.","[MineNight] » Loaded kit 2.","MineNight » Loaded kit 2.","MineNight Votes » Loaded kit 2."," [ MineNight ] » MineNight » Loaded kit 2."}){
            check(plain(MineNightMessages.format(message)).equals("MineNight » Loaded kit 2."),message);
        }
        check(plain(MineNightMessages.death("7ltq","9ltq")).equals("MineNight » 7ltq was killed by 9ltq."),"player death");
        check(plain(MineNightMessages.death("7ltq",null)).equals("MineNight » 7ltq died."),"environmental death");
        var mini=MiniMessage.miniMessage();
        Component styled=mini.deserialize("<gradient:#4682B4:#91C8FF>MineNight</gradient> <gray>» <white>Usage: /tpa");
        check(plain(MineNightMessages.format(styled)).equals("MineNight » Usage: /tpa"),"MiniMessage");
        ClickEvent accept=ClickEvent.runCommand("/tiertest accept Example");
        ClickEvent decline=ClickEvent.runCommand("/tiertest decline Example");
        HoverEvent<Component> hover=HoverEvent.showText(Component.text("Accept invitation"));
        Component buttons=Component.empty().append(Component.text("Accept",NamedTextColor.GREEN).clickEvent(accept).hoverEvent(hover)).append(Component.text(" | ")).append(Component.text("Decline",NamedTextColor.RED).clickEvent(decline));
        Component formatted=MineNightMessages.format(buttons);
        check(plain(formatted).equals("MineNight » Accept | Decline"),"buttons");
        check(clickable(formatted,accept)&&clickable(formatted,decline)&&hoverable(formatted,hover),"events");
        check(plain(MineNightMessages.format(formatted)).equals(plain(formatted)),"no duplicate prefix");
        ClickEvent link=ClickEvent.openUrl("https://minenight.de");
        check(clickable(MineNightMessages.format(Component.text("[MineNight] » ").append(Component.text("Website").clickEvent(link))),link),"link");
        check(MineNightMessages.legacy("Test").contains("§x§4§b§6§3§c§4"),"legacy RGB prefix");
        System.out.println("MineNight message formatting regression checks passed");
    }
}
