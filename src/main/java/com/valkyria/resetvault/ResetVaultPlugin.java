package com.valkyria.resetvault;

import java.io.*;
import java.nio.file.*;
import java.lang.reflect.Method;
import java.util.*;
import org.bukkit.*;
import org.bukkit.block.*;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.*;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class ResetVaultPlugin extends JavaPlugin implements Listener {
 private final String prefix="§5§lValkyria §8>> §r";
 private final Set<UUID> busy=new HashSet<>();
 private NamespacedKey key;
 private File file;
 private YamlConfiguration data;
 private boolean failed;
 private final Set<String> labels=new HashSet<>();
 private String activeSeason;
 private long activeSeasonEnd;
 private static final long DEPOSIT_WINDOW_MS=7L*24*60*60*1000;
 private static final int LIMIT=54;
 private static final int[] RANKS={3,4,6,9,12,15,18,21,27};
 @Override public void onEnable(){
  saveDefaultConfig();key=new NamespacedKey(this,"access_block");
  file=new File(getDataFolder(),"vaults.yml");data=new YamlConfiguration();
  try{if(file.exists())data.load(file);}catch(Exception e){failed=true;getLogger().severe("Unreadable vault storage: "+e);}
  getServer().getPluginManager().registerEvents(this,this);
  Bukkit.getScheduler().runTaskTimer(this,this::pollSeason,1L,100L);
  Bukkit.getScheduler().runTask(this,this::syncLabels);
 }
 private void msg(CommandSender s,String m){s.sendMessage(prefix+m);}
 private boolean save(){
  if(failed)return false;
  Path p=file.toPath().toAbsolutePath(),t=null;
  try{
   Files.createDirectories(p.getParent());t=Files.createTempFile(p.getParent(),"rv-",".tmp");
   try(FileOutputStream o=new FileOutputStream(t.toFile())){o.write(data.saveToString().getBytes(java.nio.charset.StandardCharsets.UTF_8));o.getFD().sync();}
   Files.move(t,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);return true;
  }catch(Exception e){failed=true;getLogger().severe("Vault persistence failed; locked: "+e);return false;}
  finally{if(t!=null)try{Files.deleteIfExists(t);}catch(IOException ignored){}}
 }
 // Read the authoritative season service without granting Seasons any access to RV storage.
 @SuppressWarnings({"rawtypes","unchecked"})
 private void pollSeason(){
  activeSeason=null;
  activeSeasonEnd=0;
  var plugin=Bukkit.getPluginManager().getPlugin("ValkyriaSeasons");
  if(plugin==null||!plugin.isEnabled()||failed)return;
  try{
   Class<?> api=Class.forName("com.mira.seasons.MiraSeasonsPlugin$MiraSeasonsApi",true,plugin.getClass().getClassLoader());
   Object provider=Bukkit.getServicesManager().load((Class)api);
   if(provider==null)return;
   Optional<?> current=(Optional<?>)api.getMethod("current").invoke(provider);
   if(current.isEmpty())return;
   Object record=current.get();
   String id=(String)record.getClass().getMethod("id").invoke(record);
   long start=(Long)record.getClass().getMethod("startsAt").invoke(record);
   long end=(Long)record.getClass().getMethod("endsAt").invoke(record);
   if(id==null||id.isBlank()||start>System.currentTimeMillis()||end<=System.currentTimeMillis()||end<=start)return;
   // Reject archive regressions, and use monotonic epoch timestamps for unlocking.
   long previous=data.getLong("season-start");
   String previousId=data.getString("season-id","");
   if(start<previous||(start==previous&&!previousId.equals(id)&&previous!=0))return;
   if(start>previous||!id.equals(previousId)){
    data.set("season-start",start);data.set("season-id",id);
    if(!save())return;
   }
   activeSeason=id;
   activeSeasonEnd=end;
  }catch(Exception e){activeSeason=null;}
 }
 private boolean usable(){return !failed&&activeSeason!=null;}
 private boolean depositsOpen(){long now=System.currentTimeMillis();return usable()&&getConfig().getBoolean("deposits",true)&&now<activeSeasonEnd&&activeSeasonEnd-now<=DEPOSIT_WINDOW_MS;}
 private String root(UUID id){return "players."+id;}
 private String slot(UUID id,int s){return root(id)+".slots."+s;}
 private int cap(){return Math.max(1,Math.min(LIMIT,getConfig().getInt("max-slots",54)));}
 private int rank(Player p){int n=0;for(int r:RANKS)if(p.hasPermission("valkyriarv.slots."+r))n=r;return n;}
 private int grants(UUID id){return Math.max(0,data.getInt(root(id)+".granted"));}
 private int capacity(Player p){return Math.min(cap(),rank(p)+grants(p.getUniqueId()));}
 private ItemStack stored(UUID id,int s){return data.getItemStack(slot(id,s)+".item");}
 private boolean unlocked(UUID id,int s){
  long stamp=data.getLong(slot(id,s)+".deposited-at",Long.MAX_VALUE);
  return usable()&&stamp>0&&stamp<data.getLong("season-start")&&!activeSeason.equals(data.getString(slot(id,s)+".season"));
 }
 private boolean pending(UUID id){return data.contains(root(id)+".pending");}
 private ItemStack prepare(ItemStack i){
  if(!getConfig().getBoolean("item-policy.enabled",true)||i==null||i.getType().isAir()||i.getAmount()!=1||marked(i))return null;
  String material=i.getType().name();
  if(ItemPolicy.prohibited(material)||getConfig().getStringList("item-policy.deny-materials").contains(material))return null;
  ItemStack copy=i.clone();
  ItemMeta m=copy.getItemMeta();
  if(m==null)return copy;
  var keys=m.getPersistentDataContainer().getKeys();
  if(keys.stream().anyMatch(k->k.getNamespace().equals("miraitems")&&k.getKey().startsWith("twilight_")))return null;
  String twilightItemId=m.getPersistentDataContainer().get(new org.bukkit.NamespacedKey("miraitems","item_id"),PersistentDataType.STRING);
  if(twilightItemId!=null&&twilightItemId.startsWith("twilight_"))return null;
  boolean special=keys.stream().anyMatch(k->Set.of("miraitems","valkyriaitems").contains(k.getNamespace())&&k.getKey().equals("item_id"));
  boolean voucher=keys.stream().anyMatch(k->Set.of("miraredeem","valkyriaredeem").contains(k.getNamespace())&&k.getKey().equals("redeem_id"));
  if(special||voucher)return authentic(copy,special)?i.clone():null;
  if(material.endsWith("SHULKER_BOX")||material.endsWith("BUNDLE")||m instanceof BlockStateMeta)return null;
  boolean gear=ItemPolicy.gear(material);
  for(NamespacedKey k:keys){
   if(gear&&ItemPolicy.customEnchant(k.getNamespace(),k.getKey()))m.getPersistentDataContainer().remove(k);
   else return null; // unknown custom economy items require explicit approval
  }
  if(gear){
   var lore=m.lore();
   if(lore!=null){
    var clean=new ArrayList<net.kyori.adventure.text.Component>();
    for(var line:lore)if(!net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(line).startsWith("✦ "))clean.add(line);
    while(!clean.isEmpty()&&net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(clean.getFirst()).isBlank())clean.removeFirst();
    m.lore(clean.isEmpty()?null:clean);
   }
   for(var e:new HashMap<>(m.getEnchants()).entrySet()){
    if(!e.getKey().getKey().getNamespace().equals("minecraft"))m.removeEnchant(e.getKey());
    else if(e.getValue()>e.getKey().getMaxLevel()){m.removeEnchant(e.getKey());m.addEnchant(e.getKey(),e.getKey().getMaxLevel(),false);}
   }
   copy.setItemMeta(m);
  }
  return copy;
 }
 @SuppressWarnings({"rawtypes","unchecked"})
 private boolean authentic(ItemStack i,boolean special){
  try{
   var owner=Bukkit.getPluginManager().getPlugin(special?"ValkyriaItems":"ValkyriaRedeem");
   if(owner==null||!owner.isEnabled())return false;
   if(special){
    Class<?> api=Class.forName("com.mira.items.api.MiraItemsApi",true,owner.getClass().getClassLoader());
    Object service=Bukkit.getServicesManager().load((Class)api);
    return service!=null&&Boolean.TRUE.equals(api.getMethod("isSpecial",ItemStack.class).invoke(service,i.clone()));
   }
   Object service=owner.getClass().getMethod("redeemService").invoke(owner);
   return Boolean.TRUE.equals(service.getClass().getMethod("isAuthentic",ItemStack.class).invoke(service,i.clone()));
  }catch(Exception e){return false;}
 }
 private boolean marked(ItemStack i){return i!=null&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(key,PersistentDataType.BYTE);}
 private boolean access(Block b){return b!=null&&b.getState() instanceof TileState t&&t.getPersistentDataContainer().has(key,PersistentDataType.BYTE);}
 private ItemStack accessItem(){
  ItemStack i=new ItemStack(Material.PURPLE_SHULKER_BOX);ItemMeta m=i.getItemMeta();
  m.setDisplayName("§5§lReset Vault");m.setLore(List.of("§7Permanent seasonal storage access point"));
  m.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);i.setItemMeta(m);return i;
 }
 @EventHandler(priority=EventPriority.HIGH,ignoreCancelled=true) public void place(BlockPlaceEvent e){
  if(!marked(e.getItemInHand()))return;
  if(!e.getPlayer().hasPermission("valkyriarv.admin")||!(e.getBlockPlaced().getState() instanceof TileState t)){e.setCancelled(true);return;}
  t.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);
  if(t instanceof Container c)c.getInventory().clear();
  if(!t.update(true,false))e.setCancelled(true);
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void labelPlace(BlockPlaceEvent e){
  Block b=e.getBlockPlaced();if(marked(e.getItemInHand()))Bukkit.getScheduler().runTask(this,()->{if(access(b))label(b);});
 }
 @EventHandler public void labelChunk(org.bukkit.event.world.ChunkLoadEvent e){
  for(BlockState state:e.getChunk().getTileEntities())if(access(state.getBlock()))label(state.getBlock());
 }
 @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void unloadLabels(org.bukkit.event.world.ChunkUnloadEvent e){
  for(BlockState state:e.getChunk().getTileEntities())if(access(state.getBlock()))removeLabel(state.getBlock());
 }
 private String labelId(Block b){
  return "valkyriarv_"+UUID.nameUUIDFromBytes((b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ()).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString().replace("-","");
 }
 private boolean dh(){return Bukkit.getPluginManager().isPluginEnabled("DecentHolograms");}
 private void removeLabel(Block b){removeLabel(labelId(b));}
 private void removeLabel(String id){
  if(dh())try{if(eu.decentsoftware.holograms.api.DHAPI.getHologram(id)!=null)eu.decentsoftware.holograms.api.DHAPI.removeHologram(id);}
  catch(RuntimeException|LinkageError ex){getLogger().warning("Could not remove vault hologram: "+ex.getMessage());}
  labels.remove(id);
 }
 private void label(Block b){
  if(!dh()||!getConfig().getBoolean("holograms.enabled",true)||!access(b))return;
  String id=labelId(b);removeLabel(id);
  List<String> lines=getConfig().getStringList("holograms.lines");
  if(lines.isEmpty())lines=List.of("&5&lReset Vault","&7Right-click to access");
  try{
   eu.decentsoftware.holograms.api.DHAPI.createHologram(id,b.getLocation().add(.5,getConfig().getDouble("holograms.height",1.65),.5),false,lines);
   labels.add(id);
  }catch(RuntimeException|LinkageError ex){getLogger().warning("Could not create vault hologram: "+ex.getMessage());}
 }
 private void syncLabels(){
  for(String id:new HashSet<>(labels))removeLabel(id);
  if(!getConfig().getBoolean("holograms.enabled",true))return;
  if(!dh()){getLogger().warning("DecentHolograms unavailable; ResetVault remains usable.");return;}
  for(World world:Bukkit.getWorlds())for(Chunk chunk:world.getLoadedChunks())for(BlockState state:chunk.getTileEntities())if(access(state.getBlock()))label(state.getBlock());
 }
 @Override public void onDisable(){for(String id:new HashSet<>(labels))removeLabel(id);}
 @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void interact(PlayerInteractEvent e){
  if(e.getAction()!=Action.RIGHT_CLICK_BLOCK||!access(e.getClickedBlock()))return;
  e.setCancelled(true);
  if(e.getHand()!=EquipmentSlot.HAND)return;
  if(e.getPlayer().hasPermission("valkyriarv.use"))open(e.getPlayer(),e.getPlayer().getUniqueId(),false);
 }
 @EventHandler(ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){if(access(e.getBlock()))e.setCancelled(true);}
 @EventHandler(ignoreCancelled=true) public void explode(EntityExplodeEvent e){e.blockList().removeIf(this::access);}
 @EventHandler(ignoreCancelled=true) public void explodeBlock(BlockExplodeEvent e){e.blockList().removeIf(this::access);}
 @EventHandler(ignoreCancelled=true) public void piston(BlockPistonExtendEvent e){if(e.getBlocks().stream().anyMatch(this::access))e.setCancelled(true);}
 @EventHandler(ignoreCancelled=true) public void retract(BlockPistonRetractEvent e){if(e.getBlocks().stream().anyMatch(this::access))e.setCancelled(true);}
 @EventHandler(ignoreCancelled=true) public void move(InventoryMoveItemEvent e){
  if(protectedInventory(e.getSource())||protectedInventory(e.getDestination()))e.setCancelled(true);
 }
 private boolean protectedInventory(Inventory i){return i.getHolder() instanceof BlockState s&&access(s.getBlock());}
 @EventHandler(ignoreCancelled=true) public void nativeOpen(InventoryOpenEvent e){if(protectedInventory(e.getInventory()))e.setCancelled(true);}
 private static final class Menu implements InventoryHolder{
  final UUID target;final boolean inspect;Inventory inv;
  Menu(UUID target,boolean inspect){this.target=target;this.inspect=inspect;}
  public Inventory getInventory(){return inv;}
 }
 private ItemStack locked(){ItemStack i=new ItemStack(Material.RED_STAINED_GLASS_PANE);ItemMeta m=i.getItemMeta();m.setDisplayName("§cLocked slot");i.setItemMeta(m);return i;}
 private void open(Player p,UUID id,boolean inspect){
  if(failed){msg(p,"§cVault storage unavailable.");return;}
  Menu m=new Menu(id,inspect);m.inv=Bukkit.createInventory(m,54,inspect?"Reset Vault | Inspect":"Reset Vault");
  draw(p,m);p.openInventory(m.inv);
 }
 private void draw(Player p,Menu m){
  int cap=m.inspect?LIMIT:capacity(p);
  for(int s=0;s<LIMIT;s++){ItemStack i=stored(m.target,s);m.inv.setItem(s,i!=null?i.clone():s<cap?null:locked());}
 }
 @EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
 @EventHandler public void click(InventoryClickEvent e){
  if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;
  e.setCancelled(true);
  if(!(e.getWhoClicked() instanceof Player p)||m.inspect||!p.getUniqueId().equals(m.target)||!p.hasPermission("valkyriarv.use"))return;
  pollSeason();
  if(!usable()||pending(m.target)){msg(p,"§cVault locked: no active season or pending reconciliation.");return;}
  if(e.getClick()!=ClickType.LEFT&&e.getClick()!=ClickType.SHIFT_LEFT)return;
  int raw=e.getRawSlot();
  if(raw<0)return;
  if(raw<LIMIT){withdraw(p,m,raw);return;}
  if(e.getClickedInventory()!=p.getInventory()||e.getClick()!=ClickType.SHIFT_LEFT)return;
  int source=e.getSlot();
  if(source<0||source>=36)return;
  if(!depositsOpen()){msg(p,"§cDeposits open during the final seven days of the season.");return;}
  ItemStack i=p.getInventory().getItem(source);
  ItemStack prepared=prepare(i);
  if(!getConfig().getBoolean("deposits",true)||prepared==null){msg(p,"§cOnly eligible single items may be deposited.");return;}
  int dest=-1;for(int s=0;s<capacity(p);s++)if(stored(m.target,s)==null){dest=s;break;}
  if(dest<0){msg(p,"§cNo available vault slots.");return;}
  deposit(p,m,source,dest,i.clone(),prepared);
 }
 private boolean begin(UUID id,String direction,int s,int playerSlot,ItemStack i){
  String path=root(id)+".pending";
  data.set(path+".direction",direction);data.set(path+".vault-slot",s);data.set(path+".player-slot",playerSlot);
  data.set(path+".item",i);data.set(path+".season",activeSeason);return save();
 }
 private void deposit(Player p,Menu m,int src,int dest,ItemStack i,ItemStack prepared){
  UUID id=m.target;if(!busy.add(id))return;
  try{
   if(!depositsOpen()||!begin(id,"DEPOSIT",dest,src,i))return;
   p.getInventory().setItem(src,null);
   p.saveData();
   data.set(slot(id,dest)+".item",prepared);data.set(slot(id,dest)+".season",activeSeason);data.set(slot(id,dest)+".deposited-at",data.getLong("season-start"));
   data.set(root(id)+".pending",null);
   if(save()){draw(p,m);msg(p,"§aDeposited. Unlocks next season. Ordinary gear loses custom enchantments.");getLogger().info("Deposit "+id+" slot "+dest);}
  }finally{busy.remove(id);}
 }
 private void withdraw(Player p,Menu m,int s){
  UUID id=m.target;ItemStack i=stored(id,s);
  if(i==null)return;
  if(!unlocked(id,s)){msg(p,"§cAvailable after the next season begins.");return;}
  int dst=p.getInventory().firstEmpty();if(dst<0||dst>=36){msg(p,"§cFree an inventory slot first.");return;}
  if(!busy.add(id))return;
  try{
   if(!begin(id,"WITHDRAW",s,dst,i))return;
   p.getInventory().setItem(dst,i.clone());p.saveData();
   data.set(slot(id,s),null);data.set(root(id)+".pending",null);
   if(save()){draw(p,m);msg(p,"§aWithdrawn.");getLogger().info("Withdrawal "+id+" slot "+s);}
  }finally{busy.remove(id);}
 }
 private OfflinePlayer known(String name){
  Player p=Bukkit.getPlayerExact(name);if(p!=null)return p;
  for(OfflinePlayer o:Bukkit.getOfflinePlayers())if(o.getName()!=null&&o.getName().equalsIgnoreCase(name))return o;
  return null;
 }
 @Override public boolean onCommand(CommandSender s,Command c,String label,String[] a){
  if(c.getName().equals("rv")){
   if(!(s instanceof Player p))return true;
   String warp=getConfig().getString("warp","resetvault");
   if(!warp.matches("[A-Za-z0-9_-]{1,64}")){msg(s,"§cInvalid configured warp.");return true;}
   if(Bukkit.getPluginManager().isPluginEnabled("Essentials"))p.performCommand("essentials:warp "+warp);
   else msg(s,"§cWarp provider unavailable.");
   return true;
  }
  if(!s.hasPermission("valkyriarv.admin"))return true;
  if(a.length==0){msg(s,"/vrv give|grant|revoke|inspect|slots|setwarp|deposits|status|remove|reload");return true;}
  String op=a[0].toLowerCase(Locale.ROOT);
  if(op.equals("status")){pollSeason();msg(s,"Season: "+activeSeason+" | storage: "+(failed?"LOCKED":"OK")+" | deposits: "+(depositsOpen()?"OPEN":"LOCKED")+" | policy: "+getConfig().getBoolean("item-policy.enabled"));return true;}
  if(op.equals("reload")){reloadConfig();syncLabels();msg(s,"Configuration reloaded.");return true;}
  if(op.equals("setwarp")&&a.length==2&&a[1].matches("[A-Za-z0-9_-]{1,64}")){getConfig().set("warp",a[1]);saveConfig();msg(s,"Warp saved.");return true;}
  if(op.equals("deposits")&&a.length==2&&(a[1].equals("on")||a[1].equals("off"))){getConfig().set("deposits",a[1].equals("on"));saveConfig();msg(s,"Deposit setting saved.");return true;}
  if(op.equals("remove")&&s instanceof Player p){
   Block b=p.getTargetBlockExact(6);if(!access(b)){msg(s,"Look at a ResetVault block.");return true;}
   removeLabel(b);b.setType(Material.AIR);msg(s,"Access block removed; vault contents unaffected.");return true;
  }
  if(a.length<2)return false;
  OfflinePlayer target=known(a[1]);if(target==null){msg(s,"Unknown player; use a previously joined username.");return true;}
  UUID id=target.getUniqueId();
  if(op.equals("inspect")&&s instanceof Player p){open(p,id,true);return true;}
  if(op.equals("slots")){msg(s,"Granted slots: "+grants(id)+(target.isOnline()?" | rank slots: "+rank(target.getPlayer()):" | rank slots require online player"));return true;}
  if(op.equals("give")){
   Player p=target.getPlayer();if(p==null){msg(s,"Player must be online.");return true;}
   int n=1;try{if(a.length>2)n=Integer.parseInt(a[2]);}catch(NumberFormatException e){return false;}
   if(n<1||n>64)return false;
   ItemStack item=accessItem();item.setAmount(n);
   var leftovers=p.getInventory().addItem(item);
   if(!leftovers.isEmpty())msg(s,"Inventory full; "+leftovers.values().stream().mapToInt(ItemStack::getAmount).sum()+" not issued.");
   else msg(s,"Access blocks issued.");return true;
  }
  if((op.equals("grant")||op.equals("revoke"))&&a.length==3&&!failed){
   int n;try{n=Integer.parseInt(a[2]);}catch(NumberFormatException e){return false;}
   if(n<1||n>LIMIT)return false;
   int next=op.equals("grant")?grants(id)+n:Math.max(0,grants(id)-n);
   if(op.equals("grant")&&(next>53||target.isOnline()&&rank(target.getPlayer())+next>cap())){msg(s,"§cGrant would exceed the vault capacity limit.");return true;}
   if(op.equals("grant")&&!target.isOnline()){msg(s,"§cPlayer must be online to verify rank capacity before granting slots.");return true;}
   data.set(root(id)+".granted",next);
   if(save()){msg(s,"Permanent extra slots: "+next);getLogger().info(s.getName()+" "+op+" "+id+" "+n);}
   return true;
  }
  msg(s,"Unknown command or invalid arguments.");return true;
 }
}
