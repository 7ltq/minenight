package de.minenight.events;

import de.minenight.allinone.*;
import de.minenight.tiertest.TierTestModule;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.block.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scoreboard.*;
import org.bukkit.scheduler.BukkitTask;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.io.File;
import java.time.LocalDate;
import java.time.ZoneId;

public final class MineNightEvents extends MineNightModule implements Listener {
    private static final List<String> BIOMES=List.of("plains","snow","desert","mushroom","badlands","cherry");
    private static final List<Material> ICONS=List.of(Material.GRASS_BLOCK,Material.SNOW_BLOCK,Material.SAND,Material.MYCELIUM,Material.RED_SAND,Material.CHERRY_SAPLING);
    private static final Set<String> COMMANDS=Set.of("mnevent","event","eventsettings","startevent","startforce","stopevent","pauseevent","resumeevent","eventstatus","border","rekit","drop","revive","reviveall");
    private enum Phase { IDLE, JOINING, STARTING, RUNNING, PAUSED, DROPPING }
    private Phase phase=Phase.IDLE;
    private World arena;
    private final Set<String> retiredWorlds=new HashSet<>();
    private void deleteWorldFolder(File folder){
        var root=Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();var dir=folder.toPath().toAbsolutePath().normalize();
        if(!root.equals(dir.getParent())||!dir.getFileName().toString().matches("minenight_event_[0-9a-f]{32}"))return;
        try(var paths=java.nio.file.Files.walk(dir)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())java.nio.file.Files.deleteIfExists(p);}catch(java.io.IOException ex){getLogger().warning("Event folder cleanup failed: "+ex);}
    }
    private void retire(World world){if(!world.getName().matches("minenight_event_[0-9a-f]{32}"))return;if(!world.getPlayers().isEmpty()||!Bukkit.unloadWorld(world,false)){retiredWorlds.add(world.getName());return;}retiredWorlds.remove(world.getName());File folder=world.getWorldFolder();if(core().isEnabled())Bukkit.getScheduler().runTaskAsynchronously(core(),()->deleteWorldFolder(folder));else deleteWorldFolder(folder);}
    private void retryRetired(){for(String name:new HashSet<>(retiredWorlds)){World w=Bukkit.getWorld(name);if(w!=null&&w.getPlayers().isEmpty())retire(w);}}
    private String biome="";
    private UUID host;
    private int seconds, elapsed, deaths;
    private double pausedTarget;
    private boolean rekit, soloTest;
    private record Setup(String biome,int waitSeconds,int maxPlayers,int startBorder,int endBorder,int shrinkAfter,int shrinkSeconds,boolean autoShrink,boolean solo,boolean observer) {}
    private final Map<UUID,Setup> drafts=new HashMap<>();
    private Setup active;
    private final Map<org.bukkit.Location,org.bukkit.block.BlockState> placed=new LinkedHashMap<>();
    private boolean manualBorder, eventFinished;
    private final Set<UUID> kicked=new HashSet<>();
    private boolean observer(Player p){return active!=null&&active.observer()&&p.getUniqueId().equals(host)&&joined.contains(host)&&p.getWorld()==arena;}
    private void restock(CommandSender sender){if(!control(sender)||arena==null||phase!=Phase.RUNNING){tell(sender,"No running event available or no permission.");return;}for(UUID id:alive){Player p=Bukkit.getPlayer(id);if(p==null)continue;int count=0;for(ItemStack item:p.getInventory().getStorageContents())if(item!=null&&item.getType()==Material.OBSIDIAN)count+=item.getAmount();if(count<64)p.getInventory().addItem(new ItemStack(Material.OBSIDIAN,64-count));}tell(sender,"Obsidian restocked up to 64 per player (free inventory space permitting).");}
    private void kickEvent(CommandSender sender,Player target){if(!control(sender)||arena==null||target==null||target.isDead()||!joined.contains(target.getUniqueId())||target.getUniqueId().equals(host)){tell(sender,"Cannot kick that player from the event.");return;}UUID id=target.getUniqueId();kicked.add(id);joined.remove(id);alive.remove(id);restore(target);tell(target,"You were removed from the event.");tell(sender,"Removed "+target.getName()+" from the event.");}
    private final Map<UUID,Location> dropPositions=new HashMap<>();
    private final Set<UUID> dropBlindness=new HashSet<>();
    private void clearDropBlindness(Player p){if(dropBlindness.remove(p.getUniqueId()))p.removePotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS);}
    private final Map<UUID,Location> entryPositions=new HashMap<>();
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void armorDamage(PlayerItemDamageEvent e){
        if(arena==null||e.getPlayer().getWorld()!=arena||!joined.contains(e.getPlayer().getUniqueId()))return;
        String type=e.getItem().getType().name();
        if(type.endsWith("_HELMET")||type.endsWith("_CHESTPLATE")||type.endsWith("_LEGGINGS")||type.endsWith("_BOOTS")||type.equals("ELYTRA")||type.equals("TURTLE_HELMET"))e.setCancelled(true);
    }
    private void equip(Player p){if(!ledger.contains("kit.storage"))return;p.getInventory().setStorageContents(items("kit.storage",36));p.getInventory().setArmorContents(items("kit.armor",4));p.getInventory().setItemInOffHand(ledger.getItemStack("kit.offhand",new ItemStack(Material.AIR)));p.getEnderChest().clear();}
    private BukkitTask cleanupTask;
    private void cleanPlaced(){
        if(arena==null||phase==Phase.DROPPING||cleanupTask!=null||placed.isEmpty())return;
        World world=arena;
        cleanupTask=Bukkit.getScheduler().runTaskTimer(core(),()->{
            if(arena!=world||phase==Phase.DROPPING||placed.isEmpty()){cleanupTask.cancel();cleanupTask=null;return;}
            long deadline=System.nanoTime()+8_000_000L;
            var iterator=placed.entrySet().iterator();
            for(int n=0;n<512&&iterator.hasNext()&&(n==0||System.nanoTime()<deadline);n++){
                var entry=iterator.next();entry.getValue().update(true,false);iterator.remove();
            }
        },1L,1L);
    }
    private void setBorder(double size,long time){if(arena==null||phase==Phase.DROPPING)return;manualBorder=true;arena.getWorldBorder().setSize(size,time);}
    private org.bukkit.boss.BossBar countdownBar;
    private Setup defaults(String biome,int wait){return new Setup(biome,wait,setting("max-players",32,2,100),350,setting("border-end",20,5,39),setting("shrink-after",60,0,3600),setting("shrink-seconds",300,1,3600),true,false,false);}
    private BukkitTask ticker, dropTask;
    private int floorLevel=Integer.MAX_VALUE;
    private final Set<UUID> joined=new LinkedHashSet<>(), alive=new HashSet<>(), internal=new HashSet<>();
    private final Map<UUID,Integer> kills=new HashMap<>();
    private final Map<UUID,Scoreboard> boards=new HashMap<>(), previousBoards=new HashMap<>();
    private YamlConfiguration ledger;
    private File ledgerFile;

    public static boolean locked(Player p) {
        var core=MineNightAllInOne.instance();
        return core!=null && core.module("events") instanceof MineNightEvents e && e.joined.contains(p.getUniqueId());
    }
    private void tell(CommandSender s,String msg){s.sendMessage(MineNightMessages.format(msg));}
    private void announce(String msg){for(Player p:Bukkit.getOnlinePlayers())tell(p,msg);}
    private int setting(String key,int def,int min,int max){return Math.max(min,Math.min(max,getConfig().getInt(key,def)));}
    @Override public void onEnable(){
        saveDefaultConfig();
        ledgerFile=new File(getDataFolder(),"event-ledger.yml");
        ledger=YamlConfiguration.loadConfiguration(ledgerFile);
        for(String name:COMMANDS){var c=getCommand(name);if(c!=null){c.setExecutor(this);c.setTabCompleter(this);}}
        Bukkit.getPluginManager().registerEvents(this,core());
        ticker=Bukkit.getScheduler().runTaskTimer(core(),this::tick,20L,20L);
    }
    private boolean saveLedger(){
        try{
            getDataFolder().mkdirs();
            var temp=java.nio.file.Files.createTempFile(getDataFolder().toPath(),"event-", ".yml");
            try{ledger.save(temp.toFile());java.nio.file.Files.move(temp,ledgerFile.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}
            finally{java.nio.file.Files.deleteIfExists(temp);}
            return true;
        }catch(Exception e){getLogger().severe("Event ledger write failed: "+e);return false;}
    }
    private boolean admin(CommandSender s){return s.hasPermission("minenight.events.admin");}
    private boolean control(CommandSender s){return admin(s)||(s instanceof Player p&&p.getUniqueId().equals(host));}
    private int quota(Player p){
        if(admin(p))return Integer.MAX_VALUE;
        var perms=de.minenightperms.MineNightPerms.getInstance();
        if(perms==null)return 0;
        String group=perms.getPlayerDataManager().getPlayerData(p.getUniqueId()).getGroupName();
        if(perms.getTebexRanks()!=null)group=perms.getTebexRanks().effectiveGroup(p.getUniqueId(),group);
        return group.equalsIgnoreCase("mvp")?2:group.equalsIgnoreCase("vip")?1:0;
    }
    private boolean create(CommandSender s,String type,int wait){return create(s,defaults(type,wait));}
    private boolean create(CommandSender s,Setup setup){
        String type=setup.biome();int wait=setup.waitSeconds();
        if(setup.solo()&&setup.observer()){tell(s,"Solo testing requires Player mode.");return false;}
        if(setup.solo()&&!admin(s)){tell(s,"Only admins can start a solo test.");return false;}
        if(phase!=Phase.IDLE){tell(s,"An event is already active.");return false;}
        if(!ledger.contains("kit.storage")){tell(s,"Set the event kit first with /mnevent kit create.");return false;}
        if(!BIOMES.contains(type)){tell(s,"Unknown biome.");return false;}
        Player owner=s instanceof Player p?p:null;
        String quotaPath=owner==null?"": "quota."+LocalDate.now(ZoneId.of("Europe/Berlin"))+"."+owner.getUniqueId();
        if(!admin(s)&&(owner==null||quota(owner)<=ledger.getInt(quotaPath))){tell(s,"Your daily event limit has been reached.");return false;}
        if(!Bukkit.getPluginManager().isPluginEnabled("SingleBiomePlus")){tell(s,"SingleBiomePlus is unavailable.");return false;}
        host=owner==null?null:owner.getUniqueId();biome=type;seconds=wait;phase=Phase.JOINING;
        if(owner!=null&&!admin(s)){int old=ledger.getInt(quotaPath);ledger.set(quotaPath,old+1);if(!saveLedger()){ledger.set(quotaPath,old);phase=Phase.IDLE;host=null;tell(s,"Could not save event quota.");return false;}}
        active=setup;soloTest=setup.solo();manualBorder=false;eventFinished=false;placed.clear();kicked.clear();
        try{prepareArena();}catch(Exception e){getLogger().warning("Event preparation failed: "+e);finish(false);tell(s,"Unable to create event map.");return false;}
        countdownBar=Bukkit.createBossBar("Event starts in "+seconds+"s",org.bukkit.boss.BarColor.BLUE,org.bukkit.boss.BarStyle.SOLID);
        if(owner!=null){join(owner);if(!joined.contains(owner.getUniqueId())){finish(false);tell(owner,"Could not enter the event.");return false;}}
        if(soloTest)return true;
        announce("A "+type+" solo event starts in "+seconds+" seconds. Click to join or use /event.");
        for(Player p:Bukkit.getOnlinePlayers())p.sendMessage(MineNightMessages.format(net.kyori.adventure.text.Component.text("Join Event").color(net.kyori.adventure.text.format.NamedTextColor.AQUA).clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/event"))));
        return true;
    }
    private String key(UUID id){return "restore."+id;}
    private boolean backup(Player p){
        String k=key(p.getUniqueId());
        if(ledger.contains(k))return false;
        ledger.set(k+".storage",Arrays.asList(p.getInventory().getStorageContents()));
        ledger.set(k+".armor",Arrays.asList(p.getInventory().getArmorContents()));
        ledger.set(k+".offhand",p.getInventory().getItemInOffHand());
        ledger.set(k+".ender",Arrays.asList(p.getEnderChest().getContents()));
        ledger.set(k+".mode",p.getGameMode().name());ledger.set(k+".flight",p.getAllowFlight());ledger.set(k+".flying",p.isFlying());
        ledger.set(k+".location",p.getLocation());
        ledger.set(k+".health",p.getHealth());ledger.set(k+".food",p.getFoodLevel());
        ledger.set(k+".exp",p.getExp());ledger.set(k+".level",p.getLevel());
        if(saveLedger())return true;ledger.set(k,null);return false;
    }
    private ItemStack[] items(String path,int size){
        var list=ledger.getList(path,List.of());ItemStack[] result=new ItemStack[size];
        for(int i=0;i<Math.min(size,list.size());i++)if(list.get(i) instanceof ItemStack item)result[i]=item.clone();
        return result;
    }
    private boolean teleport(Player p,Location loc){
        internal.add(p.getUniqueId());try{return p.teleport(loc);}finally{internal.remove(p.getUniqueId());}
    }
    private Location lobby(){
        return core().module("spawn") instanceof de.minenight.pracspawn.MineNightPracticeSpawn s?s.spawn():null;
    }
    private void restore(Player p){
        clearDropBlindness(p);
        UUID id=p.getUniqueId();entryPositions.remove(id);String k=key(id);
        if(countdownBar!=null)countdownBar.removePlayer(p);
        if(!ledger.contains(k)||p.isDead())return;
        Location dest=lobby();if(dest==null)dest=ledger.getLocation(k+".location");
        if(dest==null||dest.getWorld()==null||!teleport(p,dest))return;
        p.getInventory().setStorageContents(items(k+".storage",36));
        p.getInventory().setArmorContents(items(k+".armor",4));
        p.getInventory().setItemInOffHand(ledger.getItemStack(k+".offhand"));
        p.getEnderChest().setContents(items(k+".ender",27));
        p.setGameMode(GameMode.valueOf(ledger.getString(k+".mode","SURVIVAL")));
        p.setFlying(false);p.setAllowFlight(ledger.getBoolean(k+".flight",p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR));if(p.getAllowFlight())p.setFlying(ledger.getBoolean(k+".flying",false));
        p.setHealth(Math.max(1,Math.min(p.getMaxHealth(),ledger.getDouble(k+".health",20))));
        p.setFoodLevel(ledger.getInt(k+".food",20));p.setLevel(ledger.getInt(k+".level"));p.setExp((float)ledger.getDouble(k+".exp"));
        Scoreboard previous=previousBoards.remove(id);if(previous!=null)p.setScoreboard(previous);
        else if(boards.containsKey(id))p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        boards.remove(id);
        var saved=ledger.getConfigurationSection(k);var values=saved==null?Map.<String,Object>of():saved.getValues(true);
        ledger.set(k,null);if(!saveLedger())for(var entry:values.entrySet())if(!(entry.getValue() instanceof org.bukkit.configuration.ConfigurationSection))ledger.set(k+"."+entry.getKey(),entry.getValue());
    }
    private void join(Player p){
        UUID id=p.getUniqueId();
        if(phase!=Phase.JOINING){tell(p,"No event is open for joining.");return;}
        if(joined.contains(id)){tell(p,"You have already joined.");return;}
        if(kicked.contains(id)){tell(p,"You were removed from this event.");return;}
        if(TierTestModule.locked(p)||(core().module("rtpqueue") instanceof de.minenight.rtpqueue.MineNightRTPQueue q&&q.isBusy(id))||(core().module("rtp") instanceof de.minenight.rtp.MineNightRTP r&&r.isSearching(id))){tell(p,"Finish your current match first.");return;}
        if(soloTest&&!id.equals(host)){tell(p,"This is a private admin test.");return;}
        if(alive.size()>=active.maxPlayers()&&!(active.observer()&&id.equals(host))){tell(p,"The event is full.");return;}
        Location pos=safe();if(pos==null||!backup(p)){tell(p,"Unable to prepare your event entry.");return;}
        joined.add(id);previousBoards.put(id,p.getScoreboard());
        if(!teleport(p,pos)){joined.remove(id);restore(p);return;}
        entryPositions.put(id,pos.clone());p.closeInventory();equip(p);p.setGameMode(GameMode.SURVIVAL);p.setHealth(p.getMaxHealth());p.setFoodLevel(20);
        if(observer(p)){p.getInventory().clear();p.getInventory().setArmorContents(new ItemStack[4]);p.getInventory().setItemInOffHand(new ItemStack(Material.AIR));p.setAllowFlight(true);p.setFlying(true);}else{alive.add(id);kills.put(id,0);}
        updateBoard(p);
        if(countdownBar!=null)countdownBar.addPlayer(p);
        tell(p,"Joined the event. Starting in "+seconds+" seconds.");
    }
    private Location safe(){
        if(arena==null)return null;
        var rng=ThreadLocalRandom.current();
        var border=arena.getWorldBorder();
        int radius=Math.max(0,(int)(border.getSize()/2)-2);
        Location c=border.getCenter();
        double spacing=Math.min(15,Math.max(1,border.getSize()/Math.sqrt(Math.max(1,active.maxPlayers()))/2));
        Location best=null;double bestDistance=-1;
        Set<Long> sampled=new HashSet<>();
        for(int i=0;i<96;i++){
            int x=c.getBlockX()+rng.nextInt(-radius,radius+1),z=c.getBlockZ()+rng.nextInt(-radius,radius+1);
            if(!sampled.add(((long)x<<32)^(z&0xffffffffL)))continue;
            int y=arena.getHighestBlockYAt(x,z,HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if(y+2>=arena.getMaxHeight())continue;
            var floor=arena.getBlockAt(x,y,z);
            if(!floor.getType().isSolid()||floor.getType().name().endsWith("_LEAVES")||Set.of(Material.MAGMA_BLOCK,Material.CACTUS,Material.POWDER_SNOW).contains(floor.getType()))continue;
            var feet=arena.getBlockAt(x,y+1,z);var head=arena.getBlockAt(x,y+2,z);
            if(!feet.isPassable()||!head.isPassable()||feet.isLiquid()||head.isLiquid())continue;
            Location candidate=new Location(arena,x+.5,y+1,z+.5);
            if(!border.isInside(candidate))continue;
            double nearest=Double.POSITIVE_INFINITY;
            for(UUID id:joined){
                Location other=phase==Phase.JOINING?entryPositions.get(id):null;
                Player p=Bukkit.getPlayer(id);
                if(other==null&&p!=null&&p.getWorld()==arena)other=p.getLocation();
                if(other!=null&&other.getWorld()==arena){double dx=candidate.getX()-other.getX(),dz=candidate.getZ()-other.getZ();nearest=Math.min(nearest,dx*dx+dz*dz);}
            }
            if(nearest==0)continue;
            if(nearest>=spacing*spacing)return candidate;
            if(nearest>bestDistance){best=candidate;bestDistance=nearest;}
        }
        return best;
    }
    private void prepareArena(){
            String name="minenight_event_"+UUID.randomUUID().toString().replace("-","");
            var plugin=Bukkit.getPluginManager().getPlugin("SingleBiomePlus");
            var generator=plugin==null?null:plugin.getDefaultWorldGenerator(name,biome);
            if(generator==null)throw new IllegalStateException("SingleBiomePlus generator not found");
            arena=Bukkit.createWorld(new WorldCreator(name).generator(generator).generateStructures(false));
            if(arena==null)throw new IllegalStateException("Event world creation failed");
            floorLevel=Integer.MAX_VALUE;
            for(var chunk:arena.getLoadedChunks())flatten(chunk);
            arena.setPVP(false);arena.setStorm(false);arena.setThundering(false);
            var border=arena.getWorldBorder();border.setCenter(0,0);border.setSize(active.startBorder());border.setDamageAmount(1);border.setDamageBuffer(0);

    }
    private void clearCountdown(){if(countdownBar!=null){countdownBar.removeAll();countdownBar=null;}}
    private void start(){
        if(phase!=Phase.JOINING||arena==null)return;
        joined.removeIf(id->Bukkit.getPlayer(id)==null);
        alive.retainAll(joined);
        if(alive.size()<(soloTest?1:2)){announce("Event cancelled: not enough players.");finish(false);return;}
        clearCountdown();entryPositions.clear();
        phase=Phase.RUNNING;elapsed=0;deaths=0;rekit=false;arena.setPVP(true);
        for(UUID id:alive){Player p=Bukkit.getPlayer(id);if(p!=null)p.sendTitle("§aFight!","",0,30,10);}
        announce("The event has started!");
    }
    private void updateBoard(Player p){
        UUID id=p.getUniqueId();
        Scoreboard board=boards.computeIfAbsent(id,k->{
            var b=Bukkit.getScoreboardManager().getNewScoreboard();
            var o=b.registerNewObjective("mn_event",Criteria.DUMMY,net.kyori.adventure.text.minimessage.MiniMessage.miniMessage().deserialize("<bold><gradient:#4B63C4:#91B2FF>MineNight</gradient></bold>"));o.setDisplaySlot(DisplaySlot.SIDEBAR);
            for(int i=0;i<3;i++){String entry="§"+i;var team=b.registerNewTeam("line"+i);team.addEntry(entry);o.getScore(entry).setScore(3-i);}
            return b;
        });
        board.getTeam("line0").setPrefix("§fKills §8» §b"+kills.getOrDefault(id,0));
        board.getTeam("line1").setPrefix("§fBorder §8» §b"+Math.round(arena.getWorldBorder().getSize()));
        board.getTeam("line2").setPrefix("§fAlive §8» §b"+alive.size());
        if(p.getScoreboard()!=board)p.setScoreboard(board);
    }
    private void tick(){
        retryRetired();
        if(phase==Phase.JOINING){
            if(--seconds<=0)start();
            else if(countdownBar!=null){
                countdownBar.setTitle("Event starts in "+seconds+"s");
                countdownBar.setProgress(Math.max(0,Math.min(1,(double)seconds/active.waitSeconds())));
            }
        }
        if(arena==null)return;
        if(phase==Phase.PAUSED&&joined.isEmpty()){finish(false);return;}
        if(phase==Phase.RUNNING){
            elapsed++;
            if(!manualBorder&&active.autoShrink()&&elapsed==Math.max(1,active.shrinkAfter()))
                arena.getWorldBorder().setSize(active.endBorder(),active.shrinkSeconds());
            if(!soloTest&&alive.size()<=1){eventFinished=true;phase=Phase.PAUSED;arena.setPVP(false);if(alive.size()==1)announce(Bukkit.getOfflinePlayer(alive.iterator().next()).getName()+" won the event!");else announce("Event finished.");tellParticipantsEnd();return;}
            if(soloTest&&joined.isEmpty()){finish(false);return;}
        }
        for(UUID id:joined){Player p=Bukkit.getPlayer(id);if(p!=null)updateBoard(p);}
    }
    private void tellParticipantsEnd(){for(UUID id:joined){Player p=Bukkit.getPlayer(id);if(p!=null)tell(p,"Event finished. Use /event leave to return to spawn.");}}
    private void finish(boolean winner){
        dropPositions.clear();entryPositions.clear();
        if(cleanupTask!=null){cleanupTask.cancel();cleanupTask=null;}
        placed.clear();
        clearCountdown();
        if(dropTask!=null){dropTask.cancel();dropTask=null;}
        floorLevel=Integer.MAX_VALUE;
        if(winner&&alive.size()==1){UUID id=alive.iterator().next();announce(Bukkit.getOfflinePlayer(id).getName()+" won the event!");}
        phase=Phase.IDLE;
        for(UUID id:new ArrayList<>(joined)){Player p=Bukkit.getPlayer(id);if(p!=null){if(p.isDead())p.spigot().respawn();restore(p);}}
        joined.clear();alive.clear();kills.clear();host=null;seconds=0;soloTest=false;active=null;
        World old=arena;arena=null;
        if(old!=null){
            retire(old);
        }
    }
    @Override public void onDisable(){if(ticker!=null)ticker.cancel();finish(false);}
    @EventHandler(priority=EventPriority.HIGHEST) public void death(PlayerDeathEvent e){
        Player p=e.getEntity();UUID id=p.getUniqueId();
        if(arena==null||!p.getWorld().equals(arena)||!joined.contains(id))return;
        if(alive.remove(id)){deaths++;Player k=p.getKiller();if(k!=null&&alive.contains(k.getUniqueId()))kills.merge(k.getUniqueId(),1,Integer::sum);}
        e.getDrops().clear();e.setDroppedExp(0);e.setKeepInventory(true);e.setKeepLevel(true);
        Bukkit.getScheduler().runTaskLater(core(),()->{if(p.isOnline()&&p.isDead())p.spigot().respawn();},2L);
    }
    @EventHandler(priority=EventPriority.HIGHEST) public void respawn(PlayerRespawnEvent e){
        Player p=e.getPlayer();UUID id=p.getUniqueId();if(!ledger.contains(key(id)))return;
        if(arena!=null&&joined.contains(id)){Location deathLocation=p.getLocation();if(deathLocation.getWorld()==arena)e.setRespawnLocation(deathLocation);else e.setRespawnLocation(arena.getSpawnLocation());Bukkit.getScheduler().runTask(core(),()->{if(joined.contains(id)&&!alive.contains(id))p.setGameMode(GameMode.SPECTATOR);});}
        else {Location l=lobby();if(l!=null)e.setRespawnLocation(l);Bukkit.getScheduler().runTask(core(),()->restore(p));}
    }
    @EventHandler public void quit(PlayerQuitEvent e){UUID id=e.getPlayer().getUniqueId();drafts.remove(id);if(joined.remove(id)){alive.remove(id);restore(e.getPlayer());}}
    @EventHandler(priority=EventPriority.MONITOR) public void login(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(core(),()->{if(e.getPlayer().isOnline()&&ledger.contains(key(e.getPlayer().getUniqueId())))restore(e.getPlayer());},10L);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void teleportEvent(PlayerTeleportEvent e){
        UUID id=e.getPlayer().getUniqueId();if(internal.contains(id)||arena==null)return;
        if(joined.contains(id)&&ledger.contains(key(id))&&e.getTo()!=null&&!arena.equals(e.getTo().getWorld()))e.setCancelled(true);
        if(!joined.contains(id)&&e.getTo()!=null&&arena.equals(e.getTo().getWorld()))e.setCancelled(true);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void damage(EntityDamageEvent e){if(arena!=null&&arena.equals(e.getEntity().getWorld())&&(phase!=Phase.RUNNING||e.getEntity() instanceof Player p&&observer(p)))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void place(BlockPlaceEvent e){if(arena!=null&&arena.equals(e.getBlock().getWorld())&&(phase!=Phase.RUNNING||observer(e.getPlayer())))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void trackPlaced(BlockPlaceEvent e){if(arena==null||e.getBlock().getWorld()!=arena||phase!=Phase.RUNNING)return;if(e instanceof BlockMultiPlaceEvent multi){for(var state:multi.getReplacedBlockStates())placed.putIfAbsent(state.getLocation(),state);}else placed.putIfAbsent(e.getBlock().getLocation(),e.getBlockReplacedState());}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){if(arena!=null&&arena.equals(e.getBlock().getWorld())&&(phase!=Phase.RUNNING||observer(e.getPlayer())))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void command(PlayerCommandPreprocessEvent e){
        UUID id=e.getPlayer().getUniqueId();if(!joined.contains(id)||!ledger.contains(key(id)))return;
        String name=e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if(!COMMANDS.contains(name)&&!Set.of("msg","tell","w","r","discord").contains(name)){e.setCancelled(true);tell(e.getPlayer(),"Leave the event before using this command.");}
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void holdDuringDrop(PlayerMoveEvent e){if(phase!=Phase.DROPPING||arena==null||e.getPlayer().getWorld()!=arena||internal.contains(e.getPlayer().getUniqueId())||!joined.contains(e.getPlayer().getUniqueId())||e instanceof PlayerTeleportEvent)return;if(e.getTo()!=null&&(e.getFrom().getX()!=e.getTo().getX()||e.getFrom().getY()!=e.getTo().getY()||e.getFrom().getZ()!=e.getTo().getZ())){Location l=e.getFrom().clone();l.setYaw(e.getTo().getYaw());l.setPitch(e.getTo().getPitch());e.setTo(l);}}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void waitingInteract(PlayerInteractEvent e){if(arena!=null&&arena.equals(e.getPlayer().getWorld())&&(phase==Phase.JOINING||phase==Phase.DROPPING||observer(e.getPlayer())))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void waitingDrop(PlayerDropItemEvent e){if(phase==Phase.JOINING&&arena!=null&&arena.equals(e.getPlayer().getWorld()))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void waitingPickup(EntityPickupItemEvent e){if(arena!=null&&arena.equals(e.getEntity().getWorld())&&(phase==Phase.JOINING||phase==Phase.DROPPING||e.getEntity() instanceof Player p&&observer(p)))e.setCancelled(true);}
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void hostAttack(EntityDamageByEntityEvent e){if(e.getDamager() instanceof Player p&&observer(p))e.setCancelled(true);else if(e.getDamager() instanceof org.bukkit.entity.Projectile projectile&&projectile.getShooter() instanceof Player shooter&&observer(shooter))e.setCancelled(true);}
    private void revive(CommandSender s,Player p){
        if(phase!=Phase.RUNNING||p==null||!joined.contains(p.getUniqueId())||alive.contains(p.getUniqueId())||observer(p)){tell(s,"That player cannot be revived.");return;}
        Location loc=safe();if(loc==null||!teleport(p,loc)){tell(s,"No safe revive location.");return;}
        equip(p);p.setGameMode(GameMode.SURVIVAL);p.setHealth(p.getMaxHealth());p.setFoodLevel(20);p.setNoDamageTicks(100);alive.add(p.getUniqueId());
        tell(p,"You have been revived.");
    }
    private void flatten(org.bukkit.Chunk chunk){
        if(arena==null||!chunk.getWorld().equals(arena))return;
        int bottom=arena.getMinHeight();
        for(int x=0;x<16;x++)for(int z=0;z<16;z++){
            chunk.getBlock(x,bottom,z).setType(Material.BEDROCK,false);
            for(int y=bottom+1;y<=bottom+4;y++)
                if(chunk.getBlock(x,y,z).getType()==Material.BEDROCK)chunk.getBlock(x,y,z).setType(Material.DEEPSLATE,false);
        }
    }
    @EventHandler public void chunkLoad(org.bukkit.event.world.ChunkLoadEvent e){
        if(arena==null||!arena.equals(e.getWorld()))return;
        flatten(e.getChunk());
    }
    private void drop(CommandSender sender,boolean bedrock){
        if(!control(sender)||arena==null||phase!=Phase.RUNNING){tell(sender,"No running event available.");return;}
        int target=bedrock?arena.getMinHeight():0;
        if(target>=floorLevel){tell(sender,"This layer has already been dropped.");return;}
        World world=arena;
        var border=world.getWorldBorder();
        int half=(int)Math.ceil(border.getSize()/2);
        int minX=border.getCenter().getBlockX()-half-2,maxX=border.getCenter().getBlockX()+half+2;
        int minZ=border.getCenter().getBlockZ()-half-2,maxZ=border.getCenter().getBlockZ()+half+2;
        if(half>250){tell(sender,"Border is too large.");return;}
        phase=Phase.DROPPING;world.setPVP(false);border.setSize(border.getSize());
        dropPositions.clear();
        for(UUID id:joined){Player p=Bukkit.getPlayer(id);if(p!=null){Location original=p.getLocation();dropPositions.put(id,original.clone());if(alive.contains(id)){p.setAllowFlight(true);p.setFlying(true);}if(!p.hasPotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS)){p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.BLINDNESS,org.bukkit.potion.PotionEffect.INFINITE_DURATION,0,false,false,false));dropBlindness.add(id);}p.setFallDistance(0);p.sendTitle("§9§lMineNight","§fPreparing arena...",0,40,5);}}
        announce("Dropping arena to "+(bedrock?"bedrock":"deepslate")+".");
        final int[] cursor={minX,minZ};
        dropTask=Bukkit.getScheduler().runTaskTimer(core(),()->{
            if(arena!=world||phase!=Phase.DROPPING){if(dropTask!=null)dropTask.cancel();dropTask=null;return;}
            long deadline=System.nanoTime()+20_000_000L;
            for(int n=0;n<4096&&cursor[0]<=maxX&&(n==0||System.nanoTime()<deadline);n++){
                int x=cursor[0],z=cursor[1];
                int top=world.getHighestBlockYAt(x,z,HeightMap.WORLD_SURFACE);
                for(int y=top;y>target;y--)if(!world.getBlockAt(x,y,z).getType().isAir())world.getBlockAt(x,y,z).setType(Material.AIR,false);
                world.getBlockAt(x,target,z).setType(bedrock?Material.BEDROCK:Material.DEEPSLATE,false);
                if(++cursor[1]>maxZ){cursor[1]=minZ;cursor[0]++;}
            }
            if(cursor[0]<=maxX)return;
            placed.clear();floorLevel=target;dropTask.cancel();dropTask=null;
            for(UUID id:joined){Player p=Bukkit.getPlayer(id);if(p==null)continue;Location l=dropPositions.getOrDefault(id,p.getLocation()).clone();l.setX(Math.max(minX+2.5,Math.min(maxX-2.5,l.getX())));l.setZ(Math.max(minZ+2.5,Math.min(maxZ-2.5,l.getZ())));l.setY(target+1);teleport(p,l);if(alive.contains(id)){p.setFlying(false);p.setAllowFlight(false);p.setFallDistance(0);p.setNoDamageTicks(80);}clearDropBlindness(p);p.resetTitle();}
            dropPositions.clear();
            Bukkit.getScheduler().runTaskLater(core(),()->{if(arena==world&&phase==Phase.DROPPING){phase=Phase.RUNNING;world.setPVP(true);announce("Fight!");}},1L);
        },1L,1L);
    }
    private ItemStack menuItem(Material material,String name){ItemStack item=new ItemStack(material);ItemMeta meta=item.getItemMeta();meta.setDisplayName(name);item.setItemMeta(meta);return item;}
    private void menu(Player p){
        if(phase!=Phase.IDLE&&!control(p)){tell(p,"An event is already active.");return;}
        Inventory inv=Bukkit.createInventory(new Menu(phase!=Phase.IDLE),54,"MineNight Events");
        if(phase!=Phase.IDLE){
            inv.setItem(10,menuItem(Material.LIME_DYE,"§aStart now"));
            inv.setItem(12,menuItem(Material.CLOCK,"§ePause / Resume"));
            inv.setItem(14,menuItem(Material.DEEPSLATE,"§bDrop to Deepslate"));
            inv.setItem(16,menuItem(Material.BEDROCK,"§cDrop to Bedrock"));
            inv.setItem(22,menuItem(Material.TOTEM_OF_UNDYING,"§aRevive all"));
            inv.setItem(25,menuItem(Material.GOLDEN_APPLE,"§aRevive player"));
            inv.setItem(31,menuItem(Material.COMPASS,"§bBorder: "+(arena==null?active.startBorder():Math.round(arena.getWorldBorder().getSize()))+" blocks"));
            inv.setItem(24,menuItem(Material.OBSIDIAN,"§bRestock obsidian"));
            inv.setItem(26,menuItem(Material.PLAYER_HEAD,"§cKick player"));
            inv.setItem(23,menuItem(Material.TNT,"§cDestroy all blocks placed by players"));
            int[] sizes={350,200,100,50,30,20,10,5};for(int i=0;i<sizes.length;i++)inv.setItem(36+i,menuItem(Material.WHITE_STAINED_GLASS,"§bSet border "+sizes[i]+"x"+sizes[i]));
            inv.setItem(49,menuItem(Material.REDSTONE_BLOCK,"§cStop event"));
        }else{
            Setup d=drafts.computeIfAbsent(p.getUniqueId(),id->defaults("plains",setting("join-seconds",60,10,600)));
            for(int i=0;i<BIOMES.size();i++)inv.setItem(10+i,menuItem(ICONS.get(i),(d.biome().equals(BIOMES.get(i))?"§a✓ ":"§7")+BIOMES.get(i)));
            inv.setItem(19,menuItem(Material.CLOCK,"§bJoin countdown: "+d.waitSeconds()+"s"));
            inv.setItem(21,menuItem(Material.PLAYER_HEAD,"§bMax players: "+d.maxPlayers()));
            inv.setItem(23,menuItem(Material.COMPASS,"§bStart border: "+d.startBorder()));
            inv.setItem(25,menuItem(Material.ENDER_EYE,"§bFinal border: "+d.endBorder()));
            inv.setItem(28,menuItem(Material.REPEATER,"§bShrink delay: "+d.shrinkAfter()+"s"));
            inv.setItem(30,menuItem(Material.HOPPER,"§bShrink duration: "+d.shrinkSeconds()+"s"));
            inv.setItem(32,menuItem(Material.REDSTONE_TORCH,"§bAuto shrink: "+(d.autoShrink()?"ON":"OFF")));
            inv.setItem(33,menuItem(Material.FEATHER,"§bHost mode: "+(d.observer()?"Host (flight)":"Player")));
            if(admin(p))inv.setItem(34,menuItem(Material.ARMOR_STAND,"§ePrivate solo test: "+(d.solo()?"ON":"OFF")));
            inv.setItem(45,menuItem(Material.PAPER,"§7Left click + / Right click -"));
            inv.setItem(49,menuItem(Material.EMERALD_BLOCK,"§aStart event"));
            inv.setItem(53,menuItem(Material.BARRIER,"§cCancel"));
        }
        p.openInventory(inv);
    }
    private record KickMenu(int page,List<UUID> ids,boolean revive) implements InventoryHolder{public Inventory getInventory(){return null;}}
    private void kickMenu(Player p,int page){playerMenu(p,page,false);}
    private void playerMenu(Player p,int page,boolean revive){var ids=joined.stream().filter(id->revive?!alive.contains(id)&&!(active!=null&&active.observer()&&id.equals(host)):!id.equals(host)).toList();int pages=Math.max(1,(ids.size()+44)/45);page=Math.max(0,Math.min(pages-1,page));var slice=List.copyOf(ids.subList(Math.min(ids.size(),page*45),Math.min(ids.size(),page*45+45)));Inventory inv=Bukkit.createInventory(new KickMenu(page,slice,revive),54,revive?"Revive event player":"Kick event player");for(int i=0;i<slice.size();i++){String name=Bukkit.getOfflinePlayer(slice.get(i)).getName();inv.setItem(i,menuItem(Material.PLAYER_HEAD,(revive?"§a":"§c")+name));}inv.setItem(45,menuItem(Material.ARROW,"§7Previous"));inv.setItem(49,menuItem(Material.BARRIER,"§7Back"));inv.setItem(53,menuItem(Material.ARROW,"§7Next"));p.openInventory(inv);}
    @EventHandler public void kickClick(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof KickMenu m))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!control(p))return;int slot=e.getRawSlot();Bukkit.getScheduler().runTask(core(),()->{if(!p.isOnline()||!control(p)||arena==null||p.getOpenInventory().getTopInventory().getHolder()!=m)return;if(slot>=0&&slot<m.ids().size()){if(m.revive())revive(p,Bukkit.getPlayer(m.ids().get(slot)));else kickEvent(p,Bukkit.getPlayer(m.ids().get(slot)));playerMenu(p,m.page(),m.revive());}else if(slot==45)playerMenu(p,m.page()-1,m.revive());else if(slot==53)playerMenu(p,m.page()+1,m.revive());else if(slot==49)menu(p);});}
    private record Menu(boolean controls) implements InventoryHolder{public Inventory getInventory(){return null;}}
    private int adjust(int value,int step,int min,int max){return Math.max(min,Math.min(max,value+step));}
    @EventHandler public void click(InventoryClickEvent e){
        if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
        e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||e.getRawSlot()<0||e.getRawSlot()>=54)return;
        if(!e.isLeftClick()&&!e.isRightClick())return;
        int slot=e.getRawSlot(),sign=e.isRightClick()?-1:1;
        Bukkit.getScheduler().runTask(core(),()->{
            if(!p.isOnline()||p.getOpenInventory().getTopInventory().getHolder()!=m)return;
            if(m.controls()){
                if(phase==Phase.IDLE||!control(p)){p.closeInventory();return;}
                if(slot==23){cleanPlaced();return;}
                if(slot==24){restock(p);return;}
                if(slot==26){kickMenu(p,0);return;}
                if(slot==25){playerMenu(p,0,true);return;}
                if(slot>=36&&slot<=43){int[] sizes={350,200,100,50,30,20,10,5};setBorder(sizes[slot-36],0);return;}
                p.closeInventory();
                switch(slot){
                    case 10 -> start();
                    case 12 -> p.performCommand(phase==Phase.PAUSED?"resumeevent":"pauseevent");
                    case 14,16 -> drop(p,slot==16);
                    case 22 -> p.performCommand("reviveall");
                    case 49 -> finish(false);
                    default -> menu(p);
                }
                return;
            }
            if(phase!=Phase.IDLE||quota(p)<=0){p.closeInventory();return;}
            Setup d=drafts.get(p.getUniqueId());if(d==null)return;
            String b=d.biome();int w=d.waitSeconds(),max=d.maxPlayers(),bs=d.startBorder(),be=d.endBorder(),delay=d.shrinkAfter(),duration=d.shrinkSeconds();boolean auto=d.autoShrink(),solo=d.solo(),observer=d.observer();
            if(slot>=10&&slot<10+BIOMES.size())b=BIOMES.get(slot-10);
            else switch(slot){
                case 19 -> w=adjust(w,sign*10,10,600);
                case 21 -> max=adjust(max,sign*4,2,100);
                case 23 -> {bs=adjust(bs,sign*25,40,500);be=Math.min(be,bs-1);}
                case 25 -> be=adjust(be,sign*5,5,bs-1);
                case 28 -> delay=adjust(delay,sign*15,0,3600);
                case 30 -> duration=adjust(duration,sign*30,1,3600);
                case 32 -> auto=!auto;
                case 33 -> {observer=!observer;if(observer)solo=false;}
                case 34 -> {if(admin(p)){solo=!solo;if(solo)observer=false;}}
                case 49 -> {p.closeInventory();if(create(p,d))drafts.remove(p.getUniqueId());return;}
                case 53 -> {drafts.remove(p.getUniqueId());p.closeInventory();return;}
                default -> {return;}
            }
            drafts.put(p.getUniqueId(),new Setup(b,w,max,bs,be,delay,duration,auto,solo,observer));menu(p);
        });
    }
    @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu||e.getView().getTopInventory().getHolder() instanceof KickMenu)e.setCancelled(true);}
    @Override public boolean onCommand(CommandSender s,Command cmd,String label,String[] a){
        String n=cmd.getName();
        if(n.equals("mnevent")){if(!(s instanceof Player p)||!admin(s)){tell(s,"No permission.");return true;}if(a.length==2&&a[0].equalsIgnoreCase("kit")&&a[1].equalsIgnoreCase("create")){if(phase!=Phase.IDLE){tell(s,"Stop the event before saving the kit.");return true;}var previous=ledger.getConfigurationSection("kit");var old=previous==null?Map.<String,Object>of():previous.getValues(false);ledger.set("kit.storage",Arrays.asList(p.getInventory().getStorageContents()));ledger.set("kit.armor",Arrays.asList(p.getInventory().getArmorContents()));ledger.set("kit.offhand",p.getInventory().getItemInOffHand());if(saveLedger())tell(s,"Permanent event kit saved.");else{ledger.set("kit",null);for(var entry:old.entrySet())ledger.set("kit."+entry.getKey(),entry.getValue());tell(s,"Could not save event kit.");}return true;}return false;}
        if(n.equals("event")){
            if(!(s instanceof Player p))return true;
            if(a.length==0){join(p);return true;}
            if(a[0].equalsIgnoreCase("leave")){UUID id=p.getUniqueId();if(joined.remove(id)){alive.remove(id);restore(p);tell(p,"Left the event.");}return true;}
            if(a.length==2&&a[0].equalsIgnoreCase("revive")){if(control(p))revive(p,Bukkit.getPlayerExact(a[1]));else tell(p,"No permission.");return true;}
            if(a.length==2&&a[0].equalsIgnoreCase("kick")){kickEvent(p,Bukkit.getPlayerExact(a[1]));return true;}
            if(a.length==2&&a[0].equalsIgnoreCase("obsidian")&&a[1].equalsIgnoreCase("restock")){restock(p);return true;}
            if(a[0].equalsIgnoreCase("create")||a[0].equalsIgnoreCase("start")||a[0].equalsIgnoreCase("host")){if(quota(p)<=0){tell(p,"VIP or MVP is required to host events.");return true;}menu(p);return true;}
            if(a[0].equalsIgnoreCase("rekit")){tell(p,"Players cannot rekit during an event.");return true;}
            return false;
        }
        if(n.equals("eventsettings")){if(s instanceof Player p&&(quota(p)>0||control(p)))menu(p);else tell(s,"No permission.");return true;}
        if(n.equals("eventstatus")){tell(s,"Event: "+phase+" | Biome: "+biome+" | Players: "+joined.size()+" | Alive: "+alive.size());return true;}
        if(n.equals("startevent")){if(a.length!=1)return false;create(s,a[0].toLowerCase(Locale.ROOT),setting("join-seconds",60,10,600));return true;}
        if(!control(s)){tell(s,"No permission.");return true;}
        try{
            switch(n){
                case "startforce" -> start();
                case "stopevent" -> finish(false);
                case "pauseevent" -> {if(phase==Phase.RUNNING){phase=Phase.PAUSED;pausedTarget=arena.getWorldBorder().getSize();arena.getWorldBorder().setSize(pausedTarget);arena.setPVP(false);} }
                case "resumeevent" -> {if(phase==Phase.PAUSED&&!eventFinished){phase=Phase.RUNNING;arena.setPVP(true);if(active.autoShrink()&&elapsed>=active.shrinkAfter())arena.getWorldBorder().setSize(active.endBorder(),active.shrinkSeconds());}}
                case "border" -> {if(arena==null||a.length!=2)return false;double size=Double.parseDouble(a[0]);long time=Long.parseLong(a[1]);if(!Double.isFinite(size)||size<5||size>500||time<0||time>3600)return false;setBorder(size,time);}
                case "rekit" -> tell(s,"Manual rekit is disabled during events.");
                case "drop" -> {if(a.length!=1||!Set.of("deepslate","bedrock").contains(a[0]))return false;drop(s,a[0].equals("bedrock"));}
                case "revive" -> {if(a.length!=1)return false;revive(s,Bukkit.getPlayerExact(a[0]));}
                case "reviveall" -> {for(UUID id:new ArrayList<>(joined))if(!alive.contains(id)&&!(active!=null&&active.observer()&&id.equals(host)))revive(s,Bukkit.getPlayer(id));}
                default -> {return false;}
            }
        }catch(IllegalArgumentException ex){return false;}
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender s,Command c,String alias,String[] a){
        if(c.getName().equals("mnevent")&&admin(s))return a.length==1?List.of("kit"):a.length==2&&a[0].equalsIgnoreCase("kit")?List.of("create"):List.of();
        if(c.getName().equals("event")&&a.length==2&&control(s)){if(a[0].equalsIgnoreCase("kick"))return joined.stream().filter(id->!id.equals(host)).map(Bukkit::getPlayer).filter(Objects::nonNull).map(Player::getName).toList();if(a[0].equalsIgnoreCase("obsidian"))return List.of("restock");if(a[0].equalsIgnoreCase("revive"))return joined.stream().filter(id->!alive.contains(id)).map(Bukkit::getPlayer).filter(Objects::nonNull).map(Player::getName).toList();}
        if(a.length!=1)return List.of();
        return switch(c.getName()){
            case "event" -> control(s)?List.of("leave","host","create","start","kick","obsidian","revive"):List.of("leave","host","create","start");
            case "startevent" -> BIOMES;
            case "rekit" -> List.of();
            case "drop" -> control(s)?List.of("deepslate","bedrock"):List.of();
            case "revive" -> joined.stream().filter(id->!alive.contains(id)).map(Bukkit::getPlayer).filter(Objects::nonNull).map(Player::getName).toList();
            default -> List.of();
        };
    }
}
