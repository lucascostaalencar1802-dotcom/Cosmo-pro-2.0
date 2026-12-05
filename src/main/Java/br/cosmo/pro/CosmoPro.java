package br.cosmo.pro;

import org.bukkit.*;
import org.bukkit.boss.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.block.ShulkerBox;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.scoreboard.*;

import java.util.*;
import java.util.stream.Collectors;

public class CosmoPro extends JavaPlugin implements Listener, CommandExecutor {
    private NamespacedKey gemKey, menuKey;
    private final Map<String, UUID> owners = new HashMap<>();
    private final Map<UUID, String> pendingGems = new HashMap<>();
    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Integer> juggernautWins = new HashMap<>();
    private final Map<UUID, Integer> huntWins = new HashMap<>();
    private final Map<UUID, Integer> huntSurvivalMinutes = new HashMap<>();
    private final Map<UUID, String> manualTitles = new HashMap<>();
    private final Map<UUID, Integer> eventHearts = new HashMap<>();
    private final Set<UUID> eventSpectators = new HashSet<>();
    private final Set<UUID> pendingSpectator = new HashSet<>();

    private final Map<String, String> gemNames = new LinkedHashMap<>();
    private final Map<String, Material> gemIcons = new HashMap<>();
    private final Map<UUID, Long> huntOfflineSince = new HashMap<>();
    private final Map<UUID, Long> huntRewardAt = new HashMap<>();

    private org.bukkit.configuration.file.YamlConfiguration statsFile;
    private BossBar juggernautBar, huntBar;
    private UUID juggernaut, huntTarget;
    private boolean juggernautActive = false, juggernautCycleStarted = false;
    private long juggernautEndsAt = 0L, nextJuggernautAt = 0L;
    private long spectatorReturnAt = 0L, huntTargetSince = 0L;
    private BukkitTask ticker;
    private final Random random = new Random();
    private static final String GUI_TITLE = ChatColor.DARK_PURPLE + "CosmoPro - Joias";

    @Override
    public void onEnable() {
        gemNames.put("forca", "Joia da Força");
        gemNames.put("teleporte", "Joia do Teleporte");
        gemNames.put("vida", "Joia da Vida");
        gemNames.put("crescimento", "Joia do Crescimento");
        gemNames.put("fogo", "Joia do Fogo");
        gemNames.put("resistencia", "Joia da Resistência");
        gemIcons.put("forca", Material.BLAZE_POWDER);
        gemIcons.put("teleporte", Material.ENDER_PEARL);
        gemIcons.put("vida", Material.GHAST_TEAR);
        gemIcons.put("crescimento", Material.SLIME_BALL);
        gemIcons.put("fogo", Material.FIRE_CHARGE);
        gemIcons.put("resistencia", Material.SHIELD);

        gemKey = new NamespacedKey(this, "cosmo_gem");
        menuKey = new NamespacedKey(this, "cosmo_menu_icon");
        saveDefaultConfig();
        loadOwners();
        loadStats();
        Objects.requireNonNull(getCommand("cosmo")).setExecutor(this);
        Bukkit.getPluginManager().registerEvents(this, this);

        juggernautBar = Bukkit.createBossBar("", BarColor.RED, BarStyle.SOLID);
        huntBar = Bukkit.createBossBar("", BarColor.PURPLE, BarStyle.SOLID);

        ticker = Bukkit.getScheduler().runTaskTimer(this, this::tick, 20L, 20L);
        Bukkit.getScheduler().runTaskLater(this, () -> {
            refreshAllTabNames();
            if (Bukkit.getOnlinePlayers().size() >= 2) startHunt();
        }, 40L);
        getLogger().info("CosmoPro 2.0 iniciado.");
    }

    @Override
    public void onDisable() {
        if (ticker != null) ticker.cancel();
        saveOwners();
        saveStats();
        if (juggernautBar != null) juggernautBar.removeAll();
        if (huntBar != null) huntBar.removeAll();
        clearJuggernautGlow();
    }

    private void loadOwners() {
        for (String gem : gemNames.keySet()) {
            String raw = getConfig().getString("owners." + gem);
            if (raw != null) try { owners.put(gem, UUID.fromString(raw)); }
            catch (IllegalArgumentException ignored) { getLogger().warning("Dono inválido salvo para " + gem); }
        }
    }

    private void saveOwners() {
        for (String gem : gemNames.keySet()) {
            UUID owner = owners.get(gem);
            getConfig().set("owners." + gem, owner == null ? null : owner.toString());
        }
        saveConfig();
    }

    private void loadStats() {
        statsFile = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(new java.io.File(getDataFolder(), "stats.yml"));
        for (String key : statsFile.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                points.put(id, statsFile.getInt(key + ".points"));
                kills.put(id, statsFile.getInt(key + ".kills"));
                juggernautWins.put(id, statsFile.getInt(key + ".juggernautWins"));
                huntWins.put(id, statsFile.getInt(key + ".huntWins"));
                huntSurvivalMinutes.put(id, statsFile.getInt(key + ".huntSurvivalMinutes"));
                String title = statsFile.getString(key + ".manualTitle");
                if (title != null && !title.isBlank()) manualTitles.put(id, title);
            } catch (IllegalArgumentException ignored) { }
        }
    }

    private void saveStats() {
        if (statsFile == null) return;
        Set<UUID> all = new HashSet<>();
        all.addAll(points.keySet()); all.addAll(kills.keySet()); all.addAll(juggernautWins.keySet()); all.addAll(huntWins.keySet()); all.addAll(manualTitles.keySet());
        for (UUID id : all) {
            String p = id.toString();
            statsFile.set(p + ".points", points.getOrDefault(id, 0));
            statsFile.set(p + ".kills", kills.getOrDefault(id, 0));
            statsFile.set(p + ".juggernautWins", juggernautWins.getOrDefault(id, 0));
            statsFile.set(p + ".huntWins", huntWins.getOrDefault(id, 0));
            statsFile.set(p + ".huntSurvivalMinutes", huntSurvivalMinutes.getOrDefault(id, 0));
            statsFile.set(p + ".manualTitle", manualTitles.get(id));
        }
        try { statsFile.save(new java.io.File(getDataFolder(), "stats.yml")); }
        catch (java.io.IOException e) { getLogger().severe("Não foi possível salvar stats.yml: " + e.getMessage()); }
    }

    private int reward(String path, int fallback) { return Math.max(0, getConfig().getInt("points." + path, fallback)); }
    private int score(UUID id) { return points.getOrDefault(id, 0); }
    private void addPoints(UUID id, int amount, String reason) {
        if (amount <= 0) return;
        points.put(id, score(id) + amount);
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.sendMessage(ChatColor.GOLD + "+" + amount + " pontos cósmicos " + ChatColor.GRAY + "(" + reason + ")");
        saveStats(); refreshAllTabNames(); refreshAllTitles();
    }

    private ItemStack createGem(String gem) {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.LIGHT_PURPLE + gemNames.get(gem));
        meta.setLore(Arrays.asList(ChatColor.GOLD + "COSMO PRO", ChatColor.GRAY + "Joia única do servidor", ChatColor.DARK_PURPLE + "Poder especial"));
        meta.getPersistentDataContainer().set(gemKey, PersistentDataType.STRING, gem);
        item.setItemMeta(meta);
        return item;
    }

    private String getGem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(gemKey, PersistentDataType.STRING);
    }

    private ItemStack menuIcon(String gem) {
        ItemStack item = new ItemStack(gemIcons.getOrDefault(gem, Material.AMETHYST_SHARD));
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.LIGHT_PURPLE + gemNames.get(gem));
        UUID owner = owners.get(gem);
        String ownerName = owner == null ? "Sem dono" : Optional.ofNullable(Bukkit.getOfflinePlayer(owner).getName()).orElse("Jogador");
        meta.setLore(Arrays.asList(ChatColor.GRAY + "Dono: " + ownerName, ChatColor.YELLOW + "Clique para retirar sua joia"));
        meta.getPersistentDataContainer().set(menuKey, PersistentDataType.STRING, gem);
        item.setItemMeta(meta);
        return item;
    }

    private boolean hasGem(Player player, String gem) {
        for (ItemStack item : player.getInventory().getContents()) if (gem.equals(getGem(item))) return true;
        return false;
    }

    private void removeGem(Player player, String gem) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack item = player.getInventory().getItem(i);
            if (gem.equals(getGem(item))) player.getInventory().setItem(i, null);
        }
    }

    private void giveGem(Player player, String gem) {
        if (!hasGem(player, gem)) {
            Map<Integer, ItemStack> leftovers = player.getInventory().addItem(createGem(gem));
            for (ItemStack item : leftovers.values()) player.getWorld().dropItemNaturally(player.getLocation(), item);
        }
    }

    private void cleanPlayerGems(Player player) {
        Map<String, Boolean> seen = new HashMap<>();
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            String gem = getGem(item);
            if (gem == null) continue;
            boolean validOwner = player.getUniqueId().equals(owners.get(gem));
            if (!validOwner || seen.putIfAbsent(gem, true) != null) player.getInventory().setItem(slot, null);
        }
    }

    private void applyPowers(Player player) {
        cleanPlayerGems(player);
        for (ItemStack item : player.getInventory().getContents()) {
            String gem = getGem(item);
            if (gem == null || !player.getUniqueId().equals(owners.get(gem))) continue;
            switch (gem) {
                case "forca" -> effect(player, PotionEffectType.STRENGTH, 1);
                case "vida" -> { effect(player, PotionEffectType.HEALTH_BOOST, 1); effect(player, PotionEffectType.REGENERATION, 0); }
                case "crescimento" -> effect(player, PotionEffectType.JUMP_BOOST, 1);
                case "fogo" -> effect(player, PotionEffectType.FIRE_RESISTANCE, 0);
                case "resistencia" -> effect(player, PotionEffectType.RESISTANCE, 0);
                default -> { }
            }
        }
    }

    private void effect(Player player, PotionEffectType type, int amplifier) {
        player.addPotionEffect(new PotionEffect(type, 60, amplifier, true, false, true));
    }

    private void openGemMenu(Player player) {
        Inventory inv = Bukkit.createInventory(player, 27, GUI_TITLE);
        int[] slots = {10, 11, 12, 14, 15, 16};
        int i = 0;
        for (String gem : gemNames.keySet()) inv.setItem(slots[i++], menuIcon(gem));
        ItemStack info = new ItemStack(Material.NETHER_STAR);
        ItemMeta meta = info.getItemMeta(); meta.setDisplayName(ChatColor.GOLD + "Suas Joias Cósmicas");
        meta.setLore(List.of(ChatColor.GRAY + "Clique na joia que pertence a você.", ChatColor.GRAY + "Ícones são apenas visuais.")); info.setItemMeta(meta);
        inv.setItem(4, info);
        player.openInventory(inv);
    }

    private boolean isGemMenu(InventoryView view) { return view.getTitle().equals(GUI_TITLE); }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (isGemMenu(event.getView())) {
            event.setCancelled(true);
            if (!(event.getWhoClicked() instanceof Player player)) return;
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta()) return;
            String gem = clicked.getItemMeta().getPersistentDataContainer().get(menuKey, PersistentDataType.STRING);
            if (gem == null) return;
            if (!player.getUniqueId().equals(owners.get(gem))) {
                player.sendMessage(ChatColor.RED + "Essa joia não pertence a você."); return;
            }
            if (hasGem(player, gem)) {
                player.sendMessage(ChatColor.YELLOW + "Você já está carregando essa joia."); return;
            }
            if (isGemInLoadedStorage(gem)) {
                player.sendMessage(ChatColor.YELLOW + "Sua joia está guardada em um baú, barril, shulker ou baú do End. Retire-a de lá primeiro."); return;
            }
            giveGem(player, gem);
            player.sendMessage(ChatColor.GREEN + "Você retirou " + gemNames.get(gem) + "!");
            return;
        }
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();
        String a = getGem(current), b = getGem(cursor);
        if (a != null && !event.getWhoClicked().getUniqueId().equals(owners.get(a))) event.setCancelled(true);
        if (b != null && !event.getWhoClicked().getUniqueId().equals(owners.get(b))) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (isGemMenu(event.getView())) { event.setCancelled(true); return; }
        String gem = getGem(event.getOldCursor());
        if (gem != null && !event.getWhoClicked().getUniqueId().equals(owners.get(gem))) event.setCancelled(true);
    }

    private boolean shulkerContainsGem(ItemStack item, String gem) {
        if (item == null || !(item.getItemMeta() instanceof BlockStateMeta meta)) return false;
        if (meta.getBlockState() instanceof ShulkerBox shulker) {
            for (ItemStack nested : shulker.getInventory().getContents()) {
                if (gem.equals(getGem(nested)) || shulkerContainsGem(nested, gem)) return true;
            }
        }
        return false;
    }

    private boolean isGemInBlockStorage(String gem) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            for (ItemStack item : online.getInventory().getContents()) if (shulkerContainsGem(item, gem)) return true;
            for (ItemStack item : online.getEnderChest().getContents()) if (gem.equals(getGem(item)) || shulkerContainsGem(item, gem)) return true;
        }
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (org.bukkit.block.BlockState state : chunk.getTileEntities()) {
                    if (state instanceof InventoryHolder holder) {
                        for (ItemStack item : holder.getInventory().getContents()) if (gem.equals(getGem(item)) || shulkerContainsGem(item, gem)) return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean isGemInLoadedStorage(String gem) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            for (ItemStack item : online.getInventory().getContents()) if (gem.equals(getGem(item)) || shulkerContainsGem(item, gem)) return true;
            for (ItemStack item : online.getEnderChest().getContents()) if (gem.equals(getGem(item)) || shulkerContainsGem(item, gem)) return true;
        }
        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                for (org.bukkit.block.BlockState state : chunk.getTileEntities()) {
                    if (state instanceof InventoryHolder holder) {
                        for (ItemStack item : holder.getInventory().getContents()) if (gem.equals(getGem(item)) || shulkerContainsGem(item, gem)) return true;
                    }
                }
            }
        }
        return false;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        String gem = getGem(event.getItem());
        Player player = event.getPlayer();
        if (!"teleporte".equals(gem) || !player.getUniqueId().equals(owners.get(gem))) return;
        Location destination = player.getLocation().clone().add(player.getLocation().getDirection().normalize().multiply(5));
        if (destination.getBlock().isPassable() && destination.clone().add(0, 1, 0).getBlock().isPassable()) {
            player.teleport(destination); player.sendMessage(ChatColor.LIGHT_PURPLE + "Joia do Teleporte ativada!");
        }
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        String gem = getGem(event.getItemDrop().getItemStack());
        if (gem != null) { event.setCancelled(true); event.getPlayer().sendMessage(ChatColor.RED + "Você não pode jogar uma joia fora!"); }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer != null && !killer.equals(victim)) {
            kills.put(killer.getUniqueId(), kills.getOrDefault(killer.getUniqueId(), 0) + 1);
            addPoints(killer.getUniqueId(), reward("kill", 10), "abate");
            if (juggernautActive && juggernaut != null && juggernaut.equals(victim.getUniqueId())) addPoints(killer.getUniqueId(), reward("kill_juggernaut", 50), "derrotou o Juggernaut");
            if (huntTarget != null && huntTarget.equals(victim.getUniqueId())) {
                addPoints(killer.getUniqueId(), reward("hunt_kill", 200), "venceu a Caçada Cósmica");
                huntWins.put(killer.getUniqueId(), huntWins.getOrDefault(killer.getUniqueId(), 0) + 1);
                chooseNextHuntTarget();
            }
        }

        if (juggernautActive && killer != null && juggernaut != null && killer.getUniqueId().equals(juggernaut)) {
            int left = Math.max(0, eventHearts.getOrDefault(victim.getUniqueId(), 10) - 1);
            eventHearts.put(victim.getUniqueId(), left);
            victim.sendMessage(ChatColor.RED + "Você perdeu um coração do evento. Restam " + left + ".");
            if (left == 0) {
                pendingSpectator.add(victim.getUniqueId());
                if (spectatorReturnAt == 0L) spectatorReturnAt = System.currentTimeMillis() + 10L * 60L * 1000L;
            }
        }

        for (String gem : gemNames.keySet()) {
            if (!hasGem(victim, gem)) continue;
            event.getDrops().removeIf(item -> gem.equals(getGem(item)));
            if (juggernautActive) {
                pendingGems.put(victim.getUniqueId(), gem); // Joias não são roubadas durante o evento.
            } else if (killer != null && !killer.equals(victim)) {
                owners.put(gem, killer.getUniqueId());
                Bukkit.getScheduler().runTask(this, () -> { if (killer.isOnline()) giveGem(killer, gem); });
                killer.sendMessage(ChatColor.GOLD + "Você conquistou " + gemNames.get(gem) + "!");
                addPoints(killer.getUniqueId(), reward("gem", 30), "conquistou uma joia");
            } else pendingGems.put(victim.getUniqueId(), gem);
            removeGem(victim, gem);
        }
        saveOwners();
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> {
            String gem = pendingGems.remove(player.getUniqueId());
            if (gem != null && player.getUniqueId().equals(owners.get(gem))) giveGem(player, gem);
            if (pendingSpectator.remove(player.getUniqueId())) {
                player.setGameMode(GameMode.SPECTATOR); eventSpectators.add(player.getUniqueId());
                player.sendMessage(ChatColor.RED + "Você está fora da rodada. Todos os espectadores voltarão juntos.");
            
