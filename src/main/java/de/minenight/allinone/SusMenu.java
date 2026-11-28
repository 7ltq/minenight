package de.minenight.allinone;

import java.util.*;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;

final class SusMenu implements InventoryHolder {
    final UUID viewer;
    final Inventory inventory;
    final Map<Integer,Consumer<Player>> actions=new HashMap<>();
    SusMenu(Player viewer,int size,String name){
        this.viewer=viewer.getUniqueId();
        inventory=Bukkit.createInventory(this,size,Component.text("MineNight",NamedTextColor.BLUE).append(Component.text(" » "+name,NamedTextColor.GRAY)));
    }
    @Override public Inventory getInventory(){return inventory;}
    void put(int slot,ItemStack item,Consumer<Player> action){inventory.setItem(slot,item);if(action!=null)actions.put(slot,action);}
    static ItemStack icon(Material material,String title,NamedTextColor color,List<String> lines){
        ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();
        meta.displayName(Component.text(title,color).decoration(TextDecoration.ITALIC,false));
        meta.lore(lines.stream().map(line->Component.text(line,NamedTextColor.GRAY).decoration(TextDecoration.ITALIC,false)).toList());
        item.setItemMeta(meta);return item;
    }
}
