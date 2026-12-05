
package br.cosmo.pro;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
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
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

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

    private int juggerSeconds;
    private int huntSeconds;

    private boolean juggerActive = false;
    private boolean huntActive = false;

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

        getLogger().info("CosmoPro 2.0 ativado!");
        getLogger().info("As 10 Joias do Cosmo foram carregadas.");
    }

    @Override
    public void onDisable() {
        stopJugger();
        stopHunt();
        saveData();

        getLogger().info("CosmoPro 2.0 desativado.");
    }

    private void loadData() {
        if (getConfig().getConfigurationSection("players") == null) {
            return;
        }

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

        if (getConfig().getConfigurationSection("gemOwners") != null) {
            for (String gem : getConfig()
                    .getConfigurationSection("gemOwners").getKeys(false)) {
                String owner = getConfig().getString("gemOwners." + gem);

                if (owner != null) {
                    try {
                        gemOwners.put(gem, UUID.fromString(owner));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }
    }

    private void saveData() {
        for (UUID uuid : points.keySet()) {
            String path = "players." + uuid;

            getConfig().set(path + ".points", points.get(uuid));
            getConfig().set(path + ".manualTitle",
                    manualTitles.get(uuid));
        }

        for (Map.Entry<String, UUID> entry : gemOwners.entrySet()) {
            getConfig().set("gemOwners." + entry.getKey(),
                    entry.getValue().toString());
        }

        saveConfig();
    }

    private int getPoints(Player player) {
        return points.getOrDefault(player.getUniqueId(), 0);
    }

    private void addPoints(Player player, int amount) {
        UUID uuid = player.getUniqueId();

        int total = Math.max(0, getPoints(player) + amount);
        points.put(uuid, total);

        player.sendMessage(ChatColor.LIGHT_PURPLE +
                "[CosmoPro] +" + amount + " pontos! Total: " + total);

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
            player.sendMessage("§6§lPARABÉNS! Você desbloqueou o título O MESTRE!");
        }
    }

    private ItemStack createGem(Gem gem) {
        ItemStack item = new ItemStack(gem.material);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.setDisplayName("§d§lJoia do " + gem.display);
            meta.setLore(Arrays.asList(
                    "§7Uma das 10 Joias do Cosmo.",
                    "§ePoder especial: " + gem.display,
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
        if (item == null || !item.hasItemMeta()) {
            return null;
        }

        String value = item.getItemMeta()
                .getPersistentDataContainer()
                .get(gemKey, PersistentDataType.STRING);

        if (value == null) {
            return null;
        }

        try {
            return Gem.valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private boolean isGem(ItemStack item) {
        return getGem(item) != null;
    }
    
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        player.sendMessage("§d§lCOSMOPRO 2.0");
        player.sendMessage("§7Seu título: " + getTitle(player));
        player.sendMessage("§7Seus pontos: §e" + getPoints(player));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        if (juggerActive && player.getUniqueId().equals(juggernaut)) {
            stopJugger();
            scheduleJugger();
        }

        if (huntActive && player.getUniqueId().equals(huntedPlayer)) {
            stopHunt();
            scheduleHunt();
        }

        saveData();
    }
@EventHandler
public void onGemPickup(org.bukkit.event.entity.EntityPickupItemEvent event) {
    if (!(event.getEntity() instanceof Player player)) return;

    ItemStack item = event.getItem().getItemStack();
    Gem gem = getGem(item);

    if (gem == null) return;

    UUID owner = gemOwners.get(gem.name());

    if (owner != null && !owner.equals(player.getUniqueId())) {
        event.setCancelled(true);
        return;
    }

    gemOwners.putIfAbsent(gem.name(), player.getUniqueId());
}
    }

    @EventHandler
    public void onGemInventoryClick(InventoryClickEvent event) {
        ItemStack current = event.getCurrentItem();
        ItemStack cursor = event.getCursor();

        Player player = (Player) event.getWhoClicked();

        if (isGem(current) && !canUseGem(player, current)) {
            event.setCancelled(true);
        }

        if (isGem(cursor) && !canUseGem(player, cursor)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onGemDrag(InventoryDragEvent event) {
        Player player = (Player) event.getWhoClicked();

        if (isGem(event.getOldCursor()) &&
                !canUseGem(player, event.getOldCursor())) {
            event.setCancelled(true);
        }
    }

    private boolean canUseGem(Player player, ItemStack item) {
        Gem gem = getGem(item);

        if (gem == null) return true;

        UUID owner = gemOwners.get(gem.name());

        return owner == null ||
                owner.equals(player.getUniqueId());
    }

    private boolean hasGem(Player player, Gem gem) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (getGem(item) == gem) {
                return true;
            }
        }

        return false;
    }

    @EventHandler
    public void onGemUse(PlayerInteractEvent event) {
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
                player.sendMessage("§c§lJoia da Força ativada!");
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.STRENGTH, 20 * 20, 1));
            }

            case RESISTENCIA -> {
                player.sendMessage("§7§lJoia da Resistência ativada!");
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.RESISTANCE, 20 * 30, 1));
            }

            case VIDA -> {
                player.sendMessage("§c§lJoia da Vida ativada!");
                player.setHealth(Math.min(
                        player.getAttribute(Attribute.MAX_HEALTH).getValue(),
                        player.getHealth() + 8));
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.REGENERATION, 20 * 10, 1));
            }

            case FOGO -> {
                player.sendMessage("§6§lJoia do Fogo ativada!");
                player.setFireTicks(0);
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.FIRE_RESISTANCE, 20 * 60, 0));
            }

            case VELOCIDADE -> {
                player.sendMessage("§b§lJoia da Velocidade ativada!");
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SPEED, 20 * 30, 2));
            }

            case PULO -> {
                player.sendMessage("§a§lJoia do Pulo ativada!");
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.JUMP_BOOST, 20 * 30, 3));
            }

            case GELO -> {
                player.sendMessage("§b§lJoia do Gelo ativada!");
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SLOW_FALLING, 20 * 15, 0));
            }

            case TELEPORTE -> {
                player.sendMessage("§5§lJoia do Teleporte ativada!");
                player.teleport(player.getLocation().add(
                        player.getLocation().getDirection().multiply(8)));
            }

            case TAMANHO -> toggleSize(player);

            case VENTO -> {
                player.sendMessage("§f§lJoia do Vento ativada!");
                Vector direction = player.getLocation().getDirection();
                player.setVelocity(direction.multiply(2).setY(0.8));
            }
        }
    }

    private void toggleSize(Player player) {
        if (player.getAttribute(Attribute.SCALE) == null) {
            player.sendMessage("§cEscala não disponível nesta versão.");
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

    @EventHandler
    public void onCosmicDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;

        if (hasGem(player, Gem.FORCA) &&
                player.getInventory().getItemInMainHand().getType()
                        == Material.MACE) {
            event.setDamage(event.getDamage() * 2.0);
        }
    }

    @EventHandler
    public void onIceHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;

        if (!hasGem(player, Gem.GELO)) return;

        if (event.getEntity() instanceof Player target) {
            target.addPotionEffect(new PotionEffect(
                    PotionEffectType.SLOWNESS, 20 * 4, 2));
        }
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

        stopHunt();
        scheduleHunt();
    }

    private void transferGem(Player from, Player to, Gem gem) {
        if (!hasGem(from, gem)) {
            from.sendMessage("§cVocê não possui essa Joia!");
            return;
        }

        if (hasGem(to, gem)) {
            from.sendMessage("§cO jogador já possui essa Joia!");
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

        from.sendMessage("§aVocê transferiu a Joia do " +
                gem.display + ".");
        to.sendMessage("§dVocê recebeu a Joia do " +
                gem.display + "!");

        saveData();
            }
                
    // ==============================
    // JUGGERNAUT
    // ==============================

    private void startJugger() {
        if (juggerActive) return;

        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (players.isEmpty()) {
            getLogger().info("Juggernaut aguardando jogadores.");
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
        Bukkit.broadcastMessage("§7O escolhido é: §c" + selected.getName());
        Bukkit.broadcastMessage("§7Duração: §e20 minutos.");

        juggerTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!juggerActive) return;

            juggerSeconds--;

            if (juggerBar != null) {
                juggerBar.setProgress(Math.max(0,
                        juggerSeconds / 1200.0));
            }

            if (juggerSeconds <= 0) {
                Bukkit.broadcastMessage("§aO evento Juggernaut terminou!");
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

    // ==============================
    // CAÇADA CÓSMICA
    // ==============================

    private void startHunt() {
        if (huntActive) return;

        List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());

        if (players.size() < 2) {
            Bukkit.broadcastMessage(
                    "§cCaçada Cósmica precisa de pelo menos 2 jogadores."
            );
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
        Bukkit.broadcastMessage("§7Sobreviva por 10 minutos para ganhar §e200 pontos!");

        huntTask = Bukkit.getScheduler().runTaskTimer(this, () -> {
            if (!huntActive) return;

            huntSeconds--;

            if (huntBar != null) {
                huntBar.setProgress(Math.max(0,
                        huntSeconds / 600.0));
            }

            if (huntSeconds <= 0) {
                Player hunted = Bukkit.getPlayer(huntedPlayer);

                if (hunted != null) {
                    addPoints(hunted, 200);
                    hunted.sendMessage(
                            "§aVocê sobreviveu à Caçada Cósmica!"
                    );
                }

                Bukkit.broadcastMessage(
                        "§aA Caçada Cósmica terminou!"
                );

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

    // ==============================
    // COMANDOS COSMOPRO
    // ==============================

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

        switch (args[0].toLowerCase()) {
            case "pontos" -> {
                if (args.length == 1 && sender instanceof Player player) {
                    sender.sendMessage("§dSeus pontos: §e" +
                            getPoints(player));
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
                            sender.sendMessage("§cInforme um valor positivo.");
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
                    sender.sendMessage("§e- §fJoia do " +
                            gem.display);
                }

                return true;
            }

            case "dar" -> {
                if (!sender.hasPermission("cosmopro.admin")) {
                    sender.sendMessage("§cSem permissão.");
                    return true;
                }

                if (args.length < 3) {
                    sender.sendMessage(
                            "§cUso: /cosmo dar <jogador> <joia>"
                    );
                    return true;
                }

                Player target = Bukkit.getPlayerExact(args[1]);

                if (target == null) {
                    sender.sendMessage("§cJogador não encontrado.");
                    return true;
                }

                Gem gem = findGem(args[2]);

                if (gem == null) {
                    sender.sendMessage("§cJoia inválida.");
                    return true;
                }

                UUID owner = gemOwners.get(gem.name());

                if (owner != null &&
                        !owner.equals(target.getUniqueId())) {
                    sender.sendMessage(
                            "§cEssa Joia já pertence a outro jogador."
                    );
                    return true;
                }

                target.getInventory().addItem(createGem(gem));
                gemOwners.put(gem.name(), target.getUniqueId());

                sender.sendMessage("§aJoia entregue!");
                target.sendMessage("§dVocê recebeu a Joia do " +
                        gem.display + "!");

                saveData();
                return true;
            }

            case "transferir" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(
                            "§cSomente jogadores podem usar esse comando."
                    );
                    return true;
                }

                if (args.length < 3) {
                    player.sendMessage(
                            "§cUso: /cosmo transferir <joia> <jogador>"
                    );
                    return true;
                }

                Gem gem = findGem(args[1]);
                Player target = Bukkit.getPlayerExact(args[2]);

                if (gem == null || target == null) {
                    player.sendMessage(
                            "§cJoia ou jogador inválido."
                    );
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
                    sender.sendMessage(
                            "§cUso: /cosmo titulo <jogador> <titulo>"
                    );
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

                target.sendMessage("§dSeu título foi alterado para: " +
                        title);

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

    private Gem findGem(String name) {
        String normalized = name.replace("_", "")
                .replace("-", "")
                .toLowerCase(Locale.ROOT);

        for (Gem gem : Gem.values()) {
            if (gem.name().replace("_", "")
                    .equalsIgnoreCase(normalized) ||
                    gem.display.replace(" ", "")
                            .replace("ç", "c")
                            .replace("ã", "a")
                            .equalsIgnoreCase(normalized)) {
                return gem;
            }
        }

        return null;
    }
    }
                
