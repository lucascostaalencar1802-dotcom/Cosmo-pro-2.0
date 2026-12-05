
package br.cosmo.pro;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.text.Normalizer;
import java.util.*;

public class CosmoPro extends JavaPlugin implements Listener {

    private NamespacedKey gemKey;

    private final Map<UUID, Integer> points = new HashMap<>();
    private final Map<UUID, String> manualTitles = new HashMap<>();
    private final Map<String, UUID> gemOwners = new HashMap<>();

    private final Set<UUID> bigPlayers = new HashSet<>();
    private final Random random = new Random();

    private UUID juggernaut;
    private UUID huntedPlayer;

    private BossBar juggerBar;
    private BossBar huntBar;

    private BukkitTask juggerTask;
    private BukkitTask huntTask;

    private boolean juggerActive;
    private boolean huntActive;

    private int juggerSeconds;
    private int huntSeconds;

    private enum Gem {
        FORCA("Força", Material.REDSTONE_BLOCK),
        RESISTENCIA("Resistência", Material.IRON_BLOCK),
        VIDA("Vida", Material.GOLDEN_APPLE),
        FOGO("Fogo", Material.BLAZE_POWDER),
        VELOCIDADE("Velocidade", Material.SUGAR),
        PULO("Pulo", Material.RABBIT_FOOT),
        GELO("Gelo", Material.PACKED_ICE),
        TELEPORTE("Teleporte", Material.ENDER_PEARL),
        TAMANHO("Tamanho", Material.SLIME_BALL),
        VENTO("Vento", Material.FEATHER);

        final String display;
        final Material material;

        Gem(String display, Material material) {
            this.display = display;
            this.material = material;
        }
    }

    @Override
    public void onEnable() {
        gemKey = new NamespacedKey(this, "cosmo_gem");

        saveDefaultConfig();
        loadData();

        Bukkit.getPluginManager().registerEvents(this, this);

        startPointReward();
        startTabUpdate();

        getLogger().info("CosmoPro 2.0 ativado!");

        Bukkit.getScheduler().runTaskLater(this, this::startJugger, 40L * 60L * 20L);
        Bukkit.getScheduler().runTaskLater(this, this::startHunt, 60L * 20L);
    }

    @Override
    public void onDisable() {
        stopJugger();
        stopHunt();
        resetAllSizes();
        saveData();

        getLogger().info("CosmoPro 2.0 desativado.");
    }

    // ==========================================
    // DADOS
    // ==========================================

    private void loadData() {
        if (getConfig().getConfigurationSection("players") != null) {
            for (String id : getConfig().getConfigurationSection("players").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(id);

                    points.put(uuid,
                            getConfig().getInt("players." + id + ".points", 0));

                    String title = getConfig().getString(
                            "players." + id + ".manualTitle");

                    if (title != null) {
                        manualTitles.put(uuid, title);
                    }
                } catch (IllegalArgumentException ignored) {
                    getLogger().warning("UUID inválido: " + id);
                }
            }
        }

        if (getConfig().getConfigurationSection("gemOwners") != null) {
            for (String name : getConfig().getConfigurationSection("gemOwners").getKeys(false)) {
                String value = getConfig().getString("gemOwners." + name);

                if (value != null) {
                    try {
                        gemOwners.put(name, UUID.fromString(value));
                    } catch (IllegalArgumentException ignored) {
                        getLogger().warning("Proprietário inválido da joia: " + name);
                    }
                }
            }
        }
    }

    private void saveData() {
        for (UUID uuid : points.keySet()) {
            String path = "players." + uuid;

            getConfig().set(path + ".points", points.get(uuid));
            getConfig().set(path + ".manualTitle", manualTitles.get(uuid));
        }

        for (Map.Entry<String, UUID> entry : gemOwners.entrySet()) {
            getConfig().set(
                    "gemOwners." + entry.getKey(),
                    entry.getValue().toString()
            );
        }

        saveConfig();
    }

    // ==========================================
    // PONTOS E TITULOS
    // ==========================================

    private int getPoints(Player player) {
        return points.getOrDefault(player.getUniqueId(), 0);
    }

    private void addPoints(Player player, int amount) {
        if (amount <= 0) return;

        UUID uuid = player.getUniqueId();
        int total = getPoints(player) + amount;

        points.put(uuid, total);

        player.sendMessage("§d[CosmoPro] §a+" + amount +
                " pontos! Total: §e" + total);

        checkTitle(player);
        saveData();
    }

    private void startPointReward() {
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                addPoints(player, 100);
            }
        }, 12000L, 12000L);
    }

    private String getTitle(Player player) {
        UUID uuid = player.getUniqueId();

        if (manualTitles.containsKey(uuid)) {
            return manualTitles.get(uuid);
        }

        int total = getPoints(player);

        if (total >= 100000) return "§6O MESTRE";
        if (total >= 50000) return "§dLenda Cósmica";
        if (total >= 25000) return "§5Guardião Cósmico";
        if (total >= 10000) return "§bGuerreiro Cósmico";
        if (total >= 5000) return "§aExplorador Cósmico";
        if (total >= 1000) return "§eAprendiz Cósmico";

        return "§7Novato";
    }

    private void checkTitle(Player player) {
        if (getPoints(player) >= 100000 &&
                !manualTitles.containsKey(player.getUniqueId())) {
            player.sendMessage("§6§lPARABÉNS! Você desbloqueou O MESTRE!");
        }
    }

    private void startTabUpdate() {
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                player.setPlayerListName(
                        getTitle(player) + " §f" + player.getName() +
                                " §7| §e" + getPoints(player) + " pts"
                );
            }
        }, 20L, 20L);
    }

    // ==========================================
    // JOIAS
    // ==========================================

    private ItemStack createGem(Gem gem) {
        ItemStack item = new ItemStack(gem.material);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName("§d§lJoia do " + gem.display);

            meta.setLore(Arrays.asList(
                    "§7Uma das 10 Joias do Cosmo.",
                    "§ePoder: " + gem.display,
                    "§8CosmoPro 2.0"
            ));

            meta.getPersistentDataContainer().set(
                    gemKey,
                    PersistentDataType.STRING,
                    gem.name()
            );

            item.setItemMeta(meta);
        }

        return item;
    }

    private Gem getGem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;

        String value = item.getItemMeta()
                .getPersistentDataContainer()
                .get(gemKey, PersistentDataType.STRING);

        if (value == null) return null;

        try {
            return Gem.valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private boolean isGem(ItemStack item) {
        return getGem(item) != null;
    }

    private boolean hasGem(Player player, Gem gem) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (getGem(item) == gem) return true;
        }

        return false;
    }

    private boolean canUseGem(Player player, ItemStack item) {
        Gem gem = getGem(item);

        if (gem == null) return true;

        UUID owner = gemOwners.get(gem.name());

        return owner == null || owner.equals(player.getUniqueId());
    }

    // ==========================================
    // PROTECAO DAS JOIAS
    // ==========================================

    @EventHandler
    public void onGemPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;

        Gem gem = getGem(event.getItem().getItemStack());

        if (gem == null) return;

        UUID owner = gemOwners.get(gem.name());

        if (owner != null && !owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        gemOwners.putIfAbsent(gem.name(), player.getUniqueId());
    }

    @EventHandler
    public void onGemInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        if (isGem(event.getCurrentItem()) &&
                !canUseGem(player, event.getCurrentItem())) {
            event.setCancelled(true);
        }

        if (isGem(event.getCursor()) &&
                !canUseGem(player, event.getCursor())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onGemInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        if (isGem(event.getOldCursor()) &&
                !canUseGem(player, event.getOldCursor())) {
            event.setCancelled(true);
        }
    }

    // ==========================================
    // PODERES DAS JOIAS
    // ==========================================

    @EventHandler
    public void onGemUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        Gem gem = getGem(item);

        if (gem == null) return;

        if (!canUseGem(player, item)) {
            event.setCancelled(true);
            player.sendMessage("§cEsta Joia pertence a outro jogador!");
            return;
        }

        switch (gem) {
            case FORCA -> {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.STRENGTH, 20 * 20, 1));
                player.sendMessage("§c§lJoia da Força ativada!");
            }

            case RESISTENCIA -> {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.RESISTANCE, 20 * 30, 1));
                player.sendMessage("§7§lJoia da Resistência ativada!");
            }

            case VIDA -> {
                double max = player.getAttribute(Attribute.MAX_HEALTH).getValue();

                player.setHealth(Math.min(max, player.getHealth() + 8));

                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.REGENERATION, 20 * 10, 1));

                player.sendMessage("§c§lJoia da Vida ativada!");
            }

            case FOGO -> {
                player.setFireTicks(0);

                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.FIRE_RESISTANCE, 20 * 60, 0));

                player.sendMessage("§6§lJoia do Fogo ativada!");
            }

            case VELOCIDADE -> {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SPEED, 20 * 30, 2));

                player.sendMessage("§b§lJoia da Velocidade ativada!");
            }

            case PULO -> {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.JUMP_BOOST, 20 * 30, 3));

                player.sendMessage("§a§lJoia do Pulo ativada!");
            }

            case GELO -> {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SLOW_FALLING, 20 * 15, 0));

                player.sendMessage("§b§lJoia do Gelo ativada!");
            }

            case TELEPORTE -> {
                Vector direction = player.getLocation().getDirection();

                player.teleport(player.getLocation().add(
                        direction.multiply(8)));

                player.sendMessage("§5§lJoia do Teleporte ativada!");
            }

            case TAMANHO -> toggleSize(player);

            case VENTO -> {
                Vector direction = player.getLocation().getDirection();

                player.setVelocity(direction.multiply(2).setY(0.8));

                player.sendMessage("§f§lJoia do Vento ativada!");
            }
        }
    }

    private void toggleSize(Player player) {
        if (player.getAttribute(Attribute.SCALE) == null) {
            player.sendMessage("§cAtributo de tamanho indisponível.");
            return;
        }

        if (bigPlayers.contains(player.getUniqueId())) {
            player.getAttribute(Attribute.SCALE).setBaseValue(1.0);
            bigPlayers.remove(player.getUniqueId());

            player.sendMessage("§aVocê voltou ao tamanho normal!");
        } else {
            player.getAttribute(Attribute.SCALE).setBaseValue(2.0);
            bigPlayers.add(player.getUniqueId());

            player.sendMessage("§dVocê ficou gigante!");
        }
    }

    private void resetAllSizes() {
        for (UUID uuid : new HashSet<>(bigPlayers)) {
            Player player = Bukkit.getPlayer(uuid);

            if (player != null &&
                    player.getAttribute(Attribute.SCALE) != null) {
                player.getAttribute(Attribute.SCALE).setBaseValue(1.0);
            }
        }

        bigPlayers.clear();
    }

    @EventHandler
    public void onCosmicDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;

        if (hasGem(player, Gem.FORCA) &&
                player.getInventory().getItemInMainHand().getType()
                        == Material.MACE) {
            event.setDamage(event.getDamage() * 2.0);
        }

        if (hasGem(player, Gem.GELO) &&
                event.getEntity() instanceof Player target) {
            target.addPotionEffect(new PotionEffect(
                    PotionEffectType.SLOWNESS, 20 * 4, 2));
        }
    }

    // ==========================================
    // TRANSFERENCIA DE JOIAS
    // ==========================================

    private void transferGem(Player from, Player to, Gem gem) {
        if (!hasGem(from, gem)) {
            from.sendMessage("§cVocê não possui essa Joia!");
            return;
        }

        if (hasGem(to, gem)) {
            from.sendMessage("§cO jogador já possui essa Joia!");
            return;
        }

        if (to.getInventory().firstEmpty() == -1) {
            from.sendMessage("§cO inventário do jogador está cheio!");
            return;
        }

        ItemStack found = null;

        for (ItemStack item : from.getInventory().getContents()) {
            if (getGem(item) == gem) {
                found = item;
                break;
            }
        }

        if (found == null) return;

        ItemStack clone = found.clone();

        from.getInventory().removeItem(found);
        to.getInventory().addItem(clone);

        gemOwners.put(gem.name(), to.getUniqueId());

        from.sendMessage("§aVocê transferiu a Joia do " + gem.display + ".");
        to.sendMessage("§dVocê recebeu a Joia do " + gem.display + "!");

        saveData();
    }

    // ==========================================
    // JUGGERNAUT
    // ==========================================

    private void startJugger() {
        if (juggerActive) return;

        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (players.isEmpty()) {
            Bukkit.broadcastMessage("§cJuggernaut aguardando jogadores.");
            return;
        }

        Player selected = players.get(random.nextInt(players.size()));

        juggernaut = selected.getUniqueId();
        juggerActive = true;
        juggerSeconds = 1200;

        selected.setGlowing(true);

        juggerBar = Bukkit.createBossBar(
                "§c§lJUGGERNAUT: " + selected.getName(),
                BarColor.RED,
                BarStyle.SOLID
        );

        for (Player player : Bukkit.getOnlinePlayers()) {
            juggerBar.addPlayer(player);
        }

        Bukkit.broadcastMessage("§c§lJUGGERNAUT INICIADO!");
        Bukkit.broadcastMessage("§7Escolhido: §c" + selected.getName());
        Bukkit.broadcastMessage("§7Duração: §e20 minutos.");

        juggerTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!juggerActive) return;

            juggerSeconds--;

            if (juggerBar != null) {
                juggerBar.setProgress(Math.max(0, juggerSeconds / 1200.0));
            }

            if (juggerSeconds <= 0) {
                Bukkit.broadcastMessage("§aJuggernaut terminou!");
                stopJugger();
                scheduleJugger();
            }
        }, 20L, 20L);
    }

    private void stopJugger() {
        if (juggerTask != null) {
            juggerTask.cancel();
            juggerTask = null;
        }

        if (juggernaut != null) {
            Player player = Bukkit.getPlayer(juggernaut);

            if (player != null) {
                player.setGlowing(false);
            }
        }

        if (juggerBar != null) {
            juggerBar.removeAll();
            juggerBar = null;
        }

        juggerActive = false;
        juggernaut = null;
    }

    private void scheduleJugger() {
        Bukkit.getScheduler().runTaskLater(this, this::startJugger,
                40L * 60L * 20L);
    }

    // ==========================================
    // CACADA COSMICA
    // ==========================================

    private void startHunt() {
        if (huntActive) return;

        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (players.size() < 2) {
            Bukkit.broadcastMessage(
                    "§cCaçada Cósmica precisa de pelo menos 2 jogadores."
            );

            Bukkit.getScheduler().runTaskLater(this, this::startHunt,
                    60L * 20L);
            return;
        }

        Player selected = players.get(random.nextInt(players.size()));

        huntedPlayer = selected.getUniqueId();
        huntActive = true;
        huntSeconds = 600;

        huntBar = Bukkit.createBossBar(
                "§d§lCAÇADA CÓSMICA: " + selected.getName(),
                BarColor.PURPLE,
                BarStyle.SOLID
        );

        for (Player player : Bukkit.getOnlinePlayers()) {
            huntBar.addPlayer(player);
        }

        Bukkit.broadcastMessage("§d§lCAÇADA CÓSMICA INICIADA!");
        Bukkit.broadcastMessage("§7Jogador caçado: §d" + selected.getName());
        Bukkit.broadcastMessage("§7Sobreviva 10 minutos para ganhar §e200 pontos!");

        huntTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!huntActive) return;

            huntSeconds--;

            if (huntBar != null) {
                huntBar.setProgress(Math.max(0, huntSeconds / 600.0));
            }

            if (huntSeconds <= 0) {
                Player hunted = Bukkit.getPlayer(huntedPlayer);

                if (hunted != null) {
                    addPoints(hunted, 200);
                    hunted.sendMessage("§aVocê sobreviveu à Caçada Cósmica!");
                }

                Bukkit.broadcastMessage("§aCaçada Cósmica terminou!");

                stopHunt();
                scheduleHunt();
            }
        }, 20L, 20L);
    }

    private void stopHunt() {
        if (huntTask != null) {
            huntTask.cancel();
            huntTask = null;
        }

        if (huntBar != null) {
            huntBar.removeAll();
            huntBar = null;
        }

        huntActive = false;
        huntedPlayer = null;
    }

    private void scheduleHunt() {
        Bukkit.getScheduler().runTaskLater(this, this::startHunt,
                60L * 20L);
    }

    @EventHandler
    public void onHuntKill(PlayerDeathEvent event) {
        if (!huntActive) return;

        Player victim = event.getEntity();

        if (!victim.getUniqueId().equals(huntedPlayer)) return;

        Player killer = victim.getKiller();

        if (killer != null) {
            addPoints(killer, 200);
            killer.sendMessage("§dVocê venceu a Caçada Cósmica!");
        }

        Bukkit.broadcastMessage("§cO jogador caçado foi derrotado!");

        stopHunt();
        scheduleHunt();
    }

    // ==========================================
    // ENTRADA E SAIDA
    // ==========================================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        player.sendMessage("§d§lCOSMOPRO 2.0");
        player.sendMessage("§7Título: " + getTitle(player));
        player.sendMessage("§7Pontos: §e" + getPoints(player));

        if (juggerBar != null) {
            juggerBar.addPlayer(player);
        }

        if (huntBar != null) {
            huntBar.addPlayer(player);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        if (juggerActive && uuid.equals(juggernaut)) {
            stopJugger();
            scheduleJugger();
        }

        if (huntActive && uuid.equals(huntedPlayer)) {
            stopHunt();
            scheduleHunt();
        }

        if (bigPlayers.remove(uuid) &&
                player.getAttribute(Attribute.SCALE) != null) {
            player.getAttribute(Attribute.SCALE).setBaseValue(1.0);
        }

        saveData();
    }

    // ==========================================
    // COMANDOS
    // ==========================================

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!command.getName().equalsIgnoreCase("cosmo")) {
            return false;
        }

        if (args.length == 0) {
            sender.sendMessage("§d§lCOSMOPRO 2.0");
            sender.sendMessage("§e/cosmo pontos");
            sender.sendMessage("§e/cosmo ranking");
            sender.sendMessage("§e/cosmo joias");
            sender.sendMessage("§e/cosmo dar <jogador> <joia>");
            sender.sendMessage("§e/cosmo transferir <joia> <jogador>");
            sender.sendMessage("§e/cosmo titulo <jogador> <titulo>");
            sender.sendMessage("§e/cosmo jugger iniciar|parar");
            sender.sendMessage("§e/cosmo cacada iniciar|parar");
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {

            case "pontos" -> {
                if (args.length == 1 && sender instanceof Player player) {
                    sender.sendMessage("§dSeus pontos: §e" + getPoints(player));
                    return true;
                }

                if (args.length == 4 &&
                        args[1].equalsIgnoreCase("adicionar")) {

                    if (!sender.hasPermission("cosmopro.admin")) {
                        sender.sendMessage("§cSem permissão.");
                        return true;
                    }

                    Player target = Bukkit.getPlayerExact(args[2]);

                    if (target == null) {
                        sender.sendMessage("§cJogador não encontrado.");
                        return true;
                    }

                    try {
                        int amount = Integer.parseInt(args[3]);

                        if (amount <= 0) {
                            sender.sendMessage("§cUse um valor positivo.");
                            return true;
                        }

                        addPoints(target, amount);
                        sender.sendMessage("§aPontos adicionados!");

                    } catch (NumberFormatException exception) {
                        sender.sendMessage("§cQuantidade inválida.");
                    }

                    return true;
                }
            }

            case "ranking" -> {
                List<Player> ranking =
                        new ArrayList<>(Bukkit.getOnlinePlayers());

                ranking.sort((a, b) ->
                        Integer.compare(getPoints(b), getPoints(a)));

                sender.sendMessage("§d§lRANKING CÓSMICO");

                int position = 1;

                for (Player player : ranking) {
                    sender.sendMessage("§e" + position + "º §f" +
                            player.getName() + " §7- §b" +
                            getPoints(player) + " pontos §8| " +
                            getTitle(player));

                    position++;
                }

                return true;
            }

            case "joias" -> {
                sender.sendMessage("§d§lAS 10 JOIAS DO COSMO");

                for (Gem gem : Gem.values()) {
                    sender.sendMessage("§e- §fJoia do " + gem.display);
                }

                return true;
            }

            case "dar" -> {
                if (!sender.hasPermission("cosmopro.admin")) {
                    sender.sendMessage("§cSem permissão.");
                    return true;
                }

                if (args.length < 3) {
                    sender.sendMessage("§c/cosmo dar <jogador> <joia>");
                    return true;
                }

                Player target = Bukkit.getPlayerExact(args[1]);
                Gem gem = findGem(args[2]);

                if (target == null || gem == null) {
                    sender.sendMessage("§cJogador ou joia inválida.");
                    return true;
                }

                UUID owner = gemOwners.get(gem.name());

                if (owner != null &&
                        !owner.equals(target.getUniqueId())) {
                    sender.sendMessage("§cEssa Joia já tem proprietário.");
                    return true;
                }

                if (target.getInventory().firstEmpty() == -1) {
                    sender.sendMessage("§cInventário do jogador cheio.");
                    return true;
                }

                target.getInventory().addItem(createGem(gem));
                gemOwners.put(gem.name(), target.getUniqueId());

                sender.sendMessage("§aJoia entregue!");
                target.sendMessage("§dVocê recebeu a Joia do " + gem.display + "!");

                saveData();
                return true;
            }

            case "transferir" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage("§cSomente jogadores podem usar.");
                    return true;
                }

                if (args.length < 3) {
                    player.sendMessage("§c/cosmo transferir <joia> <jogador>");
                    return true;
                }

                Gem gem = findGem(args[1]);
                Player target = Bukkit.getPlayerExact(args[2]);

                if (gem == null || target == null) {
                    player.sendMessage("§cJoia ou jogador inválido.");
                    return true;
                }

                transferGem(player, target, gem);
                return true;
            }

            case "titulo" -> {
                if (!sender.hasPermission("cosmopro.admin")) {
                    sender.sendMessage("§cSem permissão.");
                    return true;
                }

                if (args.length < 3) {
                    sender.sendMessage("§c/cosmo titulo <jogador> <titulo>");
                    return true;
                }

                Player target = Bukkit.getPlayerExact(args[1]);

                if (target == null) {
                    sender.sendMessage("§cJogador não encontrado.");
                    return true;
                }

                String title = String.join(" ",
                        Arrays.copyOfRange(args, 2, args.length));

                manualTitles.put(target.getUniqueId(), title);
                saveData();

                target.sendMessage("§dSeu título foi alterado para: " + title);
                sender.sendMessage("§aTítulo atualizado!");

                return true;
            }

            case "jugger" -> {
                if (!sender.hasPermission("cosmopro.admin")) {
                    sender.sendMessage("§cSem permissão.");
                    return true;
                }

                if (args.length < 2) return false;

                if (args[1].equalsIgnoreCase("iniciar")) {
                    startJugger();
                    sender.sendMessage("§aTentando iniciar Juggernaut.");
                } else if (args[1].equalsIgnoreCase("parar")) {
                    stopJugger();
                    sender.sendMessage("§cJuggernaut encerrado.");
                }

                return true;
            }

            case "cacada" -> {
                if (!sender.hasPermission("cosmopro.admin")) {
                    sender.sendMessage("§cSem permissão.");
                    return true;
                }

                if (args.length < 2) return false;

                if (args[1].equalsIgnoreCase("iniciar")) {
                    startHunt();
                    sender.sendMessage("§aTentando iniciar Caçada Cósmica.");
                } else if (args[1].equalsIgnoreCase("parar")) {
                    stopHunt();
                    sender.sendMessage("§cCaçada Cósmica encerrada.");
                }

                return true;
            }
        }

        sender.sendMessage("§cComando inválido. Use /cosmo.");
        return true;
    }

    // ==========================================
    // LOCALIZAR JOIA PELO NOME
    // ==========================================

    private Gem findGem(String name) {
        String normalized = normalize(name);

        for (Gem gem : Gem.values()) {
            if (normalize(gem.name()).equals(normalized) ||
                    normalize(gem.display).equals(normalized)) {
                return gem;
            }
        }

        return null;
    }

    private String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replace("_", "")
                .replace("-", "")
                .replace(" ", "")
                .toLowerCase(Locale.ROOT);
    }
                                        }
                    
