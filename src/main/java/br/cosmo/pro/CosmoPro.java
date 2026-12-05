
package br.cosmo.pro;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

import java.util.*;

public class CosmoPro extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey gemKey;
    private NamespacedKey iceKey;

    private final Map<String, UUID> owners = new HashMap<>();
    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, String> manualTitles = new HashMap<>();

    private final Set<UUID> bigPlayers = new HashSet<>();

    private final List<String> gems = Arrays.asList(
            "Forca",
            "Resistencia",
            "Vida",
            "Fogo",
            "Velocidade",
            "Pulo",
            "Gelo",
            "Teleporte",
            "Tamanho",
            "Vento"
    );

    private BossBar juggerBar;
    private BossBar huntBar;

    private UUID juggerPlayer;
    private UUID huntedPlayer;

    private boolean juggerActive = false;
    private boolean huntActive = false;

    private int juggerSeconds = 0;
    private int huntSeconds = 0;

    private int juggerTask = -1;
    private int huntTask = -1;

    @Override
    public void onEnable() {

        gemKey = new NamespacedKey(this, "cosmo_gem");
        iceKey = new NamespacedKey(this, "cosmo_ice");

        saveDefaultConfig();
        loadData();

        getServer().getPluginManager().registerEvents(this, this);

        Objects.requireNonNull(getCommand("cosmo"))
                .setExecutor(this);

        startPassivePowers();
        startPointReward();
        startTabUpdate();

        // Primeiro Juggernaut depois de 40 minutos.
        getServer().getScheduler().runTaskLater(
                this,
                this::startJugger,
                20L * 60 * 40
        );

        // Primeira Caçada depois de 10 minutos.
        getServer().getScheduler().runTaskLater(
                this,
                this::startHunt,
                20L * 60 * 10
        );

        getLogger().info("CosmoPro 2.0 ativado!");
    }

    @Override
    public void onDisable() {
        saveData();
        stopJugger();
        stopHunt();
        getLogger().info("CosmoPro desativado!");
    }

    // =====================================================
    // SALVAMENTO
    // =====================================================

    private void loadData() {

        if (getConfig().isConfigurationSection("owners")) {
            for (String key : getConfig().getConfigurationSection("owners").getKeys(false)) {
                String value = getConfig().getString("owners." + key);

                if (value != null) {
                    try {
                        owners.put(key, UUID.fromString(value));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }

        if (getConfig().isConfigurationSection("points")) {
            for (String key : getConfig().getConfigurationSection("points").getKeys(false)) {
                try {
                    points.put(
                            UUID.fromString(key),
                            getConfig().getInt("points." + key)
                    );
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        if (getConfig().isConfigurationSection("titles")) {
            for (String key : getConfig().getConfigurationSection("titles").getKeys(false)) {
                try {
                    manualTitles.put(
                            UUID.fromString(key),
                            getConfig().getString("titles." + key, "")
                    );
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    private void saveData() {

        getConfig().set("owners", null);
        getConfig().set("points", null);
        getConfig().set("titles", null);

        for (Map.Entry<String, UUID> entry : owners.entrySet()) {
            getConfig().set(
                    "owners." + entry.getKey(),
                    entry.getValue().toString()
            );
        }

        for (Map.Entry<UUID, Integer> entry : points.entrySet()) {
            getConfig().set(
                    "points." + entry.getKey(),
                    entry.getValue()
            );
        }

        for (Map.Entry<UUID, String> entry : manualTitles.entrySet()) {
            getConfig().set(
                    "titles." + entry.getKey(),
                    entry.getValue()
            );
        }

        saveConfig();
    }

    // =====================================================
    // PONTOS E TÍTULOS
    // =====================================================

    private int getPoints(UUID uuid) {
        return points.getOrDefault(uuid, 0);
    }

    private void addPoints(Player player, int amount) {

        int total = getPoints(player.getUniqueId()) + amount;

        points.put(player.getUniqueId(), total);

        player.sendMessage(
                ChatColor.GOLD + "+" + amount +
                " pontos cósmicos! Total: " + total
        );

        if (total >= 100000 &&
                !manualTitles.containsKey(player.getUniqueId())) {
            player.sendMessage(
                    ChatColor.LIGHT_PURPLE +
                    "Você conquistou o título O MESTRE!"
            );
        }

        updateTab();
        saveData();
    }

    private String getTitle(Player player) {

        String manual = manualTitles.get(player.getUniqueId());

        if (manual != null && !manual.isEmpty()) {
            return manual;
        }

        if (getPoints(player.getUniqueId()) >= 100000) {
            return ChatColor.LIGHT_PURPLE + "[O MESTRE]";
        }

        return ChatColor.GRAY + "[Novato]";
    }

    private void updateTab() {

        for (Player player : Bukkit.getOnlinePlayers()) {

            player.setPlayerListName(
                    getTitle(player) +
                    ChatColor.WHITE + " " +
                    player.getName() +
                    ChatColor.GOLD + " [" +
                    getPoints(player.getUniqueId()) +
                    "]"
            );
        }
    }

    private void startTabUpdate() {

        Bukkit.getScheduler().runTaskTimer(
                this,
                this::updateTab,
                20L,
                100L
        );
    }

    private void startPointReward() {

        Bukkit.getScheduler().runTaskTimer(
                this,
                () -> {
                    for (Player player : Bukkit.getOnlinePlayers()) {
                        addPoints(player, 100);
                    }
                },
                20L * 60 * 10,
                20L * 60 * 10
        );
    }

    // =====================================================
    // JOIAS
    // =====================================================

    private boolean isGem(ItemStack item) {
        return item != null &&
                item.hasItemMeta() &&
                item.getItemMeta().getPersistentDataContainer()
                        .has(gemKey, PersistentDataType.STRING);
    }

    private String getGem(ItemStack item) {

        if (!isGem(item)) {
            return null;
        }

        return item.getItemMeta()
                .getPersistentDataContainer()
                .get(gemKey, PersistentDataType.STRING);
    }

    private ItemStack createGem(String name) {

        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();

        meta.setDisplayName(
                ChatColor.LIGHT_PURPLE + "Joia do Cosmo: " +
                ChatColor.GOLD + name
        );

        meta.setLore(Arrays.asList(
                ChatColor.GRAY + "Uma joia de poder cósmico.",
                ChatColor.DARK_PURPLE + "CosmoPro 2.0"
        ));

        meta.getPersistentDataContainer().set(
                gemKey,
                PersistentDataType.STRING,
                name
        );

        item.setItemMeta(meta);

        return item;
    }

    private boolean hasGem(Player player, String name) {

        for (ItemStack item : player.getInventory().getContents()) {
            if (name.equals(getGem(item))) {
                return true;
            }
        }

        return false;
    }

    private String getGemOwnerName(String name) {

        UUID uuid = owners.get(name);

        if (uuid == null) {
            return "Sem dono";
        }

        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);

        return offline.getName() == null
                ? uuid.toString()
                : offline.getName();
    }

    private void giveGem(Player player, String name) {

        if (!gems.contains(name)) {
            player.sendMessage(ChatColor.RED + "Joia desconhecida.");
            return;
        }

        if (owners.containsKey(name)) {
            player.sendMessage(
                    ChatColor.RED + "Essa joia já possui um dono: " +
                    getGemOwnerName(name)
            );
            return;
        }

        owners.put(name, player.getUniqueId());

        player.getInventory().addItem(createGem(name));

        player.sendMessage(
                ChatColor.LIGHT_PURPLE +
                "Você recebeu a Joia do Cosmo: " + name
        );

        saveData();
    }

    // =====================================================
    // PROTEÇÃO DAS JOIAS
    // =====================================================

    @EventHandler
    public void onGemPickup(EntityPickupItemEvent event) {

        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        ItemStack item = event.getItem().getItemStack();

        if (!isGem(item)) {
            return;
        }

        String name = getGem(item);
        UUID owner = owners.get(name);

        if (owner != null &&
                !owner.equals(player.getUniqueId())) {

            event.setCancelled(true);

            player.sendMessage(
                    ChatColor.RED +
                    "Essa joia pertence a outro jogador!"
            );

            return;
        }

        if (owner == null) {
            owners.put(name, player.getUniqueId());
            saveData();
        }
    }

    @EventHandler
    public void onGemInventoryClick(InventoryClickEvent event) {

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        checkGemAccess(event, player, current);
        checkGemAccess(event, player, cursor);
    }

    private void checkGemAccess(
            InventoryClickEvent event,
            Player player,
            ItemStack item
    ) {

        if (!isGem(item)) {
            return;
        }

        String name = getGem(item);
        UUID owner = owners.get(name);

        if (owner != null &&
                !owner.equals(player.getUniqueId())) {

            event.setCancelled(true);

            player.sendMessage(
                    ChatColor.RED +
                    "Você não é o dono dessa joia!"
            );
        }
    }

    @EventHandler
    public void onGemDrag(InventoryDragEvent event) {

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        ItemStack item = event.getOldCursor();

        if (!isGem(item)) {
            return;
        }

        UUID owner = owners.get(getGem(item));

        if (owner != null &&
                !owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // =====================================================
    // TRANSFERÊNCIA
    // =====================================================

    private void transferGem(Player from, Player to, String name) {

        if (!gems.contains(name)) {
            from.sendMessage(ChatColor.RED + "Joia desconhecida.");
            return;
        }

        if (!from.getUniqueId().equals(owners.get(name))) {
            from.sendMessage(
                    ChatColor.RED + "Você não é o dono dessa joia."
            );
            return;
        }

        if (!hasGem(from, name)) {
            from.sendMessage(
                    ChatColor.RED + "Você precisa estar segurando a joia no inventário."
            );
            return;
        }

        owners.put(name, to.getUniqueId());

        for (ItemStack item : from.getInventory().getContents()) {
            if (name.equals(getGem(item))) {
                from.getInventory().remove(item);
                break;
            }
        }

        to.getInventory().addItem(createGem(name));

        from.sendMessage(
                ChatColor.GREEN + "Joia transferida para " + to.getName()
        );

        to.sendMessage(
                ChatColor.LIGHT_PURPLE +
                "Você recebeu a Joia do Cosmo: " + name
        );

        saveData();
    }

    // =====================================================
    // PODERES PASSIVOS
    // =====================================================

    private void startPassivePowers() {

        Bukkit.getScheduler().runTaskTimer(
                this,
                () -> {

                    for (Player player : Bukkit.getOnlinePlayers()) {

                        if (hasGem(player, "Resistencia")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.RESISTANCE,
                                            60,
                                            0,
                                            true,
                                            false
                                    )
                            );
                        }

                        if (hasGem(player, "Vida")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.REGENERATION,
                                            60,
                                            0,
                                            true,
                                            false
                                    )
                            );
                        }

                        if (hasGem(player, "Velocidade")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.SPEED,
                                            60,
                                            1,
                                            true,
                                            false
                                    )
                            );
                        }

                        if (hasGem(player, "Pulo")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.JUMP_BOOST,
                                            60,
                                            1,
                                            true,
                                            false
                                    )
                            );
                        }

                        if (hasGem(player, "Fogo")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.FIRE_RESISTANCE,
                                            60,
                                            0,
                                            true,
                                            false
                                    )
                            );
                        }

                        if (hasGem(player, "Gelo")) {
                            player.addPotionEffect(
                                    new PotionEffect(
                                            PotionEffectType.SLOW_FALLING,
                                            60,
                                            0,
                                            true,
                                            false
                                    )
                            );
                        }
                    }
                },
                20L,
                40L
        );
    }

    // =====================================================
    // JOIA DA FORÇA
    // =====================================================

    @EventHandler
    public void onCosmicDamage(EntityDamageByEntityEvent event) {

        if (!(event.getDamager() instanceof Player player)) {
            return;
        }

        if (!hasGem(player, "Forca")) {
            return;
        }

        if (player.getInventory().getItemInMainHand().getType()
                == Material.MACE) {

            event.setDamage(event.getDamage() * 2.0);
        }
    }

    // =====================================================
    // PODERES ATIVOS
    // =====================================================

    @EventHandler
    public void onGemUse(PlayerInteractEvent event) {

        if (event.getAction() != Action.RIGHT_CLICK_AIR &&
                event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player player = event.getPlayer();

        ItemStack item = event.getItem();

        if (!isGem(item)) {
            return;
        }

        String name = getGem(item);

        if (!player.getUniqueId().equals(owners.get(name))) {
            return;
        }

        switch (name) {

            case "Fogo" -> {

                SmallFireball fireball =
                        player.launchProjectile(SmallFireball.class);

                fireball.setIsIncendiary(true);
                fireball.setYield(1.0F);

                player.sendMessage(
                        ChatColor.RED + "Poder da Joia do Fogo!"
                );

                event.setCancelled(true);
            }

            case "Gelo" -> {

                Snowball snowball =
                        player.launchProjectile(Snowball.class);

                snowball.getPersistentDataContainer().set(
                        iceKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

                player.sendMessage(
                        ChatColor.AQUA + "Poder da Joia do Gelo!"
                );

                event.setCancelled(true);
            }

            case "Teleporte" -> {

                Location target = player.getTargetBlock(
                        null,
                        30
                ).getLocation().add(0, 1, 0);

                if (target.getBlock().isPassable() &&
                        target.clone().add(0, 1, 0).getBlock().isPassable()) {

                    player.teleport(target);

                    player.sendMessage(
                            ChatColor.LIGHT_PURPLE +
                            "Teleporte cósmico!"
                    );
                }

                event.setCancelled(true);
            }

            case "Vento" -> {

                Vec
