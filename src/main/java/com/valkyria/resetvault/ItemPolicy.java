package com.valkyria.resetvault;
import java.util.Set;
final class ItemPolicy {
 private static final Set<String> DENIED=Set.of("MACE","BEDROCK","END_PORTAL_FRAME","BARRIER","COMMAND_BLOCK","CHAIN_COMMAND_BLOCK","REPEATING_COMMAND_BLOCK","STRUCTURE_BLOCK","STRUCTURE_VOID","JIGSAW","DEBUG_STICK","KNOWLEDGE_BOOK","LIGHT","END_PORTAL","NETHER_PORTAL","END_GATEWAY","SPAWNER","TRIAL_SPAWNER","VAULT","REINFORCED_DEEPSLATE","BUDDING_AMETHYST","PLAYER_HEAD","DRAGON_EGG");
 static boolean prohibited(String m){return DENIED.contains(m)||m.equals("SPEAR")||m.endsWith("_SPEAR")||m.endsWith("_SPAWN_EGG")||m.endsWith("_COMMAND_BLOCK_MINECART")||m.equals("COMMAND_BLOCK_MINECART");}
 static boolean gear(String m){return m.matches(".*_(HELMET|CHESTPLATE|LEGGINGS|BOOTS|SWORD|AXE|PICKAXE|SHOVEL|HOE)")||Set.of("BOW","CROSSBOW","TRIDENT","SHIELD","ELYTRA","FISHING_ROD","SHEARS","FLINT_AND_STEEL","BRUSH").contains(m);}
 static boolean customEnchant(String namespace,String key){return Set.of("miraenchantments","valkyriaenchantments","valkyriaenchants").contains(namespace)&&key.startsWith("enchant_");}
}
