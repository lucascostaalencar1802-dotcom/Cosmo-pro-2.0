package br.cosmo.pro;

import org.bukkit.;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.;
import org.bukkit.command.;
import org.bukkit.entity.;
import org.bukkit.event.;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.;
import org.bukkit.inventory.;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.util.Vector;

import java.util.*;

public class CosmoPro extends JavaPlugin implements Listener {

private NamespacedKey gemKey, ownerKey, iceKey;  

private final Map<String, UUID> owners = new HashMap<>();  
private final Map<UUID, Integer> points = new HashMap<>();  
private final Map<UUID, String> manualTitles = new HashMap<>();  
private final Map<UUID, Long> cooldowns = new HashMap<>();  

private final String[] gems = {  
    "Forca", "Resistencia", "Vida", "Fogo",  
    "Velocidade", "Pulo", "Gelo",  
    "Teleporte", "Tamanho", "Vento"  
};  

private UUID juggernaut;  
private UUID huntedPlayer;  

private BossBar juggerBar;  
private BossBar huntBar;  

private int juggerSeconds;  
private int huntSeconds;  

private boolean juggerRunning = false;  
private boolean huntRunning = false;  

@Override  
public void onEnable() {  
    gemKey = new NamespacedKey(this, "cosmo_gem");  
    ownerKey = new NamespacedKey(this, "cosmo_owner");  
    iceKey = new NamespacedKey(this, "cosmo_ice");  

    saveDefaultConfig();  
    loadOwners();  
    loadPoints();  
    loadTitles();  

    Bukkit.getPluginManager().registerEvents(this, this);  

    Bukkit.getScheduler().runTaskTimer(  
        this, this::applyPassivePowers, 20L, 40L  
    );  

    Bukkit.getScheduler().runTaskTimer(  
        this, this::updateTab, 20L, 40L  
    );  

    // Juggernaut: primeiro evento após 40 minutos.  
    Bukkit.getScheduler().runTaskLater(  
        this, this::startJuggernaut, 20L * 60 * 40  
    );  

    // Caçada Cósmica.  
    Bukkit.getScheduler().runTaskLater(  
        this, this::startHunt, 20L * 60 * 10  
    );  

    getLogger().info("CosmoPro 2.1 iniciado!");  
}  

@Override  
public void onDisable() {  
    saveOwners();  
    savePoints();  
    saveTitles();  

    if (juggerBar != null) juggerBar.removeAll();  
    if (huntBar != null) huntBar.removeAll();  

    for (Player p : Bukkit.getOnlinePlayers()) {  
        p.setGlowing(false);  
        p.setPlayerListName(p.getName());  
    }  

    getLogger().info("CosmoPro 2.1 desligado!");  
}  

// =====================================  
// SALVAMENTO  
// =====================================  

private void loadOwners() {  
    if (getConfig().isConfigurationSection("owners")) {  
        for (String gem : getConfig()  
            .getConfigurationSection("owners").getKeys(false)) {  
            try {  
                owners.put(gem, UUID.fromString(  
                    getConfig().getString("owners." + gem)  
                ));  
            } catch (Exception ignored) {}  
        }  
    }  
}  

private void saveOwners() {  
    getConfig().set("owners", null);  

    for (Map.Entry<String, UUID> e : owners.entrySet()) {  
        getConfig().set("owners." + e.getKey(),  
            e.getValue().toString());  
    }  

    saveConfig();  
}  

private void loadPoints() {  
    if (!getConfig().isConfigurationSection("points")) return;  

    for (String id : getConfig()  
        .getConfigurationSection("points").getKeys(false)) {  
        try {  
            points.put(UUID.fromString(id),  
                getConfig().getInt("points." + id));  
        } catch (Exception ignored) {}  
    }  
}  

private void savePoints() {  
    getConfig().set("points", null);  

    for (Map.Entry<UUID, Integer> e : points.entrySet()) {  
        getConfig().set("points." + e.getKey(),  
            e.getValue());  
    }  

    saveConfig();  
}  

private void loadTitles() {  
    if (!getConfig().isConfigurationSection("titles")) return;  

    for (String id : getConfig()  
        .getConfigurationSection("titles").getKeys(false)) {  
        String title = getConfig().getString("titles." + id);  

        try {  
            manualTitles.put(UUID.fromString(id), title);  
        } catch (Exception ignored) {}  
    }  
}  

private void saveTitles() {  
    getConfig().set("titles", null);  

    for (Map.Entry<UUID, String> e : manualTitles.entrySet()) {  
        getConfig().set("titles." + e.getKey(),  
            e.getValue());  
    }  

    saveConfig();  
}  

// =====================================  
// PONTOS E TÍTULOS  
// =====================================  

public int getPoints(UUID uuid) {  
    return points.getOrDefault(uuid, 0);  
}  

public void addPoints(Player player, int amount) {  
    if (amount <= 0) return;  

    UUID id = player.getUniqueId();  

    points.put(id, getPoints(id) + amount);  
    savePoints();  

    player.sendMessage("§d✦ +" + amount  
        + " pontos cósmicos! Total: " + getPoints(id));  

    updateTab();  
}  

private String getTitle(Player player) {  
    String manual = manualTitles.get(player.getUniqueId());  

    if (manual != null && !manual.isEmpty()) {  
        return manual;  
    }  

    if (getPoints(player.getUniqueId()) >= 100000) {  
        return "§5§lO MESTRE";  
    }  

    return "§7Iniciante";  
}  

private void updateTab() {  
    for (Player player : Bukkit.getOnlinePlayers()) {  
        player.setPlayerListName(  
            getTitle(player) + " §f" + player.getName()  
            + " §8| §d" + getPoints(player.getUniqueId())  
        );  
    }  
}  

private void showRanking(Player viewer) {  
    List<Player> online = new ArrayList<>(Bukkit.getOnlinePlayers());  

    online.sort((a, b) -> Integer.compare(  
        getPoints(b.getUniqueId()),  
        getPoints(a.getUniqueId())  
    ));  

    viewer.sendMessage("§5§l===== RANKING CÓSMICO =====");  

    int position = 1;  

    for (Player player : online) {  
        if (position > 10) break;  

        viewer.sendMessage("§d#" + position + " §f"  
            + player.getName() + " §7- §b"  
            + getPoints(player.getUniqueId()) + " pontos");  

        position++;  
    }  

    viewer.sendMessage("§5§l==========================");  
}  

// =====================================  
// JUGGERNAUT  
// =====================================  

private void startJuggernaut() {  
    List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());  

    if (players.isEmpty()) {  
        Bukkit.getScheduler().runTaskLater(  
            this, this::startJuggernaut, 20L * 60 * 5  
        );  
        return;  
    }  

    Player selected = players.get(  
        new Random().nextInt(players.size())  
    );  

    juggernaut = selected.getUniqueId();  
    juggerRunning = true;  
    juggerSeconds = 20 * 60;  

    selected.setGlowing(true);  

    juggerBar = Bukkit.createBossBar(  
        "§c§lJUGGERNAUT §f- 20:00",  
        BarColor.RED,  
        BarStyle.SOLID  
    );  

    juggerBar.setProgress(1.0);  

    for (Player p : Bukkit.getOnlinePlayers()) {  
        juggerBar.addPlayer(p);  
    }  

    Bukkit.broadcastMessage("§c§lJUGGERNAUT!");  
    Bukkit.broadcastMessage("§e" + selected.getName()  
        + " §cé o Juggernaut!");  

    Bukkit.getScheduler().runTaskTimer(this, task -> {  
        if (!juggerRunning) {  
            task.cancel();  
            return;  
        }  

        if (juggernaut == null) {  
            task.cancel();  
            return;  
        }  

        Player current = Bukkit.getPlayer(juggernaut);  

        if (current == null || !current.isOnline()) {  
            endJuggernaut();  
            task.cancel();  
            return;  
        }  

        juggerSeconds--;  

        int minutes = juggerSeconds / 60;  
        int seconds = juggerSeconds % 60;  

        juggerBar.setTitle(String.format(  
            "§c§lJUGGERNAUT §f- %02d:%02d",  
            minutes, seconds  
        ));  

        juggerBar.setProgress(Math.max(  
            0.0, juggerSeconds / 1200.0  
        ));  

        if (juggerSeconds <= 0) {  
            endJuggernaut();  
            task.cancel();  
        }  

    }, 20L, 20L);  
}  

private void endJuggernaut() {  
    if (juggernaut != null) {  
        Player old = Bukkit.getPlayer(juggernaut);  

        if (old != null) old.setGlowing(false);  
    }  

    if (juggerBar != null) {  
        juggerBar.removeAll();  
        juggerBar = null;  
    }  

    juggernaut = null;  
    juggerRunning = false;  

    Bukkit.broadcastMessage("§cO evento Juggernaut terminou!");  

    // Próximo evento após 40 minutos.  
    Bukkit.getScheduler().runTaskLater(  
        this, this::startJuggernaut, 20L * 60 * 40  
    );  
}  

// =====================================  
// CAÇADA CÓSMICA  
// =====================================  

private void startHunt() {  
    List<Player> players = new ArrayList<>(Bukkit.getOnlinePlayers());  

    if (players.isEmpty()) {  
        Bukkit.getScheduler().runTaskLater(  
            this, this::startHunt, 20L * 60  
        );  
        return;  
    }  

    Player selected = players.get(  
        new Random().nextInt(players.size())  
    );  

    huntedPlayer = selected.getUniqueId();  
    huntRunning = true;  
    huntSeconds = 10 * 60;  

    huntBar = Bukkit.createBossBar(  
        "§5§lCAÇADA CÓSMICA §f- 10:00",  
        BarColor.PURPLE,  
        BarStyle.SOLID  
    );  

    for (Player p : Bukkit.getOnlinePlayers()) {  
        huntBar.addPlayer(p);  
    }  

    Bukkit.broadcastMessage("§5§lCAÇADA CÓSMICA!");  
    Bukkit.broadcastMessage("§e" + selected.getName()  
        + " §7é o jogador caçado!");  

    Bukkit.getScheduler().runTaskTimer(this, task -> {  
        if (!huntRunning) {  
            task.cancel();  
            return;  
        }  

        Player target = Bukkit.getPlayer(huntedPlayer);  

        if (target == null || !target.isOnline()) {  
            endHunt();  
            task.cancel();  
            return;  
        }  

        huntSeconds--;  

        int minutes = huntSeconds / 60;  
        int seconds = huntSeconds % 60;  

        huntBar.setTitle(String.format(  
            "§5§lCAÇADA CÓSMICA §f- %02d:%02d",  
            minutes, seconds  
        ));  

        huntBar.setProgress(Math.max(  
            0.0, huntSeconds / 600.0  
        ));  

        if (huntSeconds <= 0) {  
            addPoints(target, 200);  

            Bukkit.broadcastMessage("§a" + target.getName()  
                + " sobreviveu à Caçada Cósmica e ganhou 200 pontos!");  

            endHunt();  
            task.cancel();  
        }  

    }, 20L, 20L);  
}  

private void endHunt() {  
    if (huntBar != null) {  
        huntBar.removeAll();  
        huntBar = null;  
    }  

    huntedPlayer = null;  
    huntRunning = false;  

    Bukkit.getScheduler().runTaskLater(  
        this, this::startHunt, 20L * 60  
    );  
}  

@EventHandler  
public void onHuntedDeath(PlayerDeathEvent event) {  
    Player victim = event.getEntity();  

    if (!huntRunning || huntedPlayer == null) return;  
    if (!victim.getUniqueId().equals(huntedPlayer)) return;  

    Player killer = victim.getKiller();  

    if (killer != null) {  
        addPoints(killer, 200);  

        Bukkit.broadcastMessage("§c" + killer.getName()  
            + " derrotou o jogador caçado e ganhou 200 pontos!");  
    }  

    endHunt();  
}  

@EventHandler  
public void onJoin(PlayerJoinEvent event) {  
    Player player = event.getPlayer();  

    if (juggerBar != null) juggerBar.addPlayer(player);  
    if (huntBar != null) huntBar.addPlayer(player);  

    Bukkit.getScheduler().runTaskLater(  
        this, this::updateTab, 20L  
    );  
}  

@EventHandler  
public void onQuit(PlayerQuitEvent event) {  
    Player player = event.getPlayer();  

    if (juggernaut != null &&  
        juggernaut.equals(player.getUniqueId())) {  
        endJuggernaut();  
    }  

    if (huntedPlayer != null &&  
        huntedPlayer.equals(player.getUniqueId())) {  
        endHunt();  
    }  
}  

// =====================================  
// JOIAS  
// =====================================  

public ItemStack createGem(String name, UUID owner) {  
    ItemStack item = new ItemStack(Material.AMETHYST_SHARD);  
    ItemMeta meta = item.getItemMeta();  

    meta.setDisplayName("§d✦ Joia do " + name);  
    meta.setLore(Arrays.asList(  
        "§7Joia Cósmica",  
        "§5Propriedade registrada",  
        "§7Portador: " + owner  
    ));  

    meta.getPersistentDataContainer().set(  
        gemKey, PersistentDataType.STRING, name  
    );  

    meta.getPersistentDataContainer().set(  
        ownerKey, PersistentDataType.STRING, owner.toString()  
    );  

    item.setItemMeta(meta);  
    return item;  
}  

private String getGem(ItemStack item) {  
    if (item == null || !item.hasItemMeta()) return null;  

    return item.getItemMeta().getPersistentDataContainer()  
        .get(gemKey, PersistentDataType.STRING);  
}  

private UUID getOwner(ItemStack item) {  
    if (item == null || !item.hasItemMeta()) return null;  

    String value = item.getItemMeta().getPersistentDataContainer()  
        .get(ownerKey, PersistentDataType.STRING);  

    try {  
        return value == null ? null : UUID.fromString(value);  
    } catch (Exception e) {  
        return null;  
    }  
}  

private boolean isValidGem(ItemStack item) {  
    String gem = getGem(item);  
    UUID owner = getOwner(item);  

    return gem != null && owner != null  
        && owner.equals(owners.get(gem));  
}  

private void transferGem(Player from, Player to, String gem) {  
    if (!from.getUniqueId().equals(owners.get(gem))) {  
        from.sendMessage("§cVocê não é o dono dessa joia.");  
        return;  
    }  

    ItemStack found = null;  

    for (ItemStack item : from.getInventory().getContents()) {  
        if (gem.equals(getGem(item)) && isValidGem(item)) {  
            found = item;  
            break;  
        }  
    }  

    if (found == null) {  
        from.sendMessage("§cVocê precisa ter a joia no inventário.");  
        return;  
    }  

    if (to.getInventory().firstEmpty() == -1) {  
        from.sendMessage("§cO inventário do jogador está cheio.");  
        return;  
    }  

    from.getInventory().removeItem(found);  
    owners.put(gem, to.getUniqueId());  

    to.getInventory().addItem(  
        createGem(gem, to.getUniqueId())  
    );  

    saveOwners();  

    from.sendMessage("§aJoia transferida para " + to.getName() + "!");  
    to.sendMessage("§dVocê recebeu a Joia do " + gem + "!");  
}  

@EventHandler  
public void onPickup(EntityPickupItemEvent event) {  
    if (!(event.getEntity() instanceof Player)) return;  

    Player player = (Player) event.getEntity();  
    ItemStack item = event.getItem().getItemStack();  

    if (getGem(item) == null) return;  

    if (!player.getUniqueId().equals(getOwner(item))  
        || !isValidGem(item)) {  
        event.setCancelled(true);  
    }  
}  

@EventHandler  
public void onInventoryClick(InventoryClickEvent event) {  
    if (!(event.getWhoClicked() instanceof Player)) return;  

    Player player = (Player) event.getWhoClicked();  

    ItemStack current = event.getCurrentItem();  
    ItemStack cursor = event.getCursor();  

    if (getGem(current) != null &&  
        (!isValidGem(current) ||  
        !player.getUniqueId().equals(getOwner(current)))) {  
        event.setCancelled(true);  
        return;  
    }  

    if (getGem(cursor) != null &&  
        (!isValidGem(cursor) ||  
        !player.getUniqueId().equals(getOwner(cursor)))) {  
        event.setCancelled(true);  
    }  
}  

// =====================================  
// PODERES PASSIVOS  
// =====================================  

private void applyPassivePowers() {  
    for (Player player : Bukkit.getOnlinePlayers()) {  
        boolean strength = false;  
        boolean resistance = false;  
        boolean life = false;  
        boolean speed = false;  
        boolean jump = false;  

        for (ItemStack item : player.getInventory().getContents()) {  
            if (!isValidGem(item)) continue;  

            switch (getGem(item)) {  
                case "Forca": strength = true; break;  
                case "Resistencia": resistance = true; break;  
                case "Vida": life = true; break;  
                case "Velocidade": speed = true; break;  
                case "Pulo": jump = true; break;  
            }  
        }  

        if (strength) applyEffect(player, PotionEffectType.STRENGTH, 1);  
        if (resistance) applyEffect(player, PotionEffectType.RESISTANCE, 1);  
        if (life) applyEffect(player, PotionEffectType.HEALTH_BOOST, 2);  
        if (speed) applyEffect(player, PotionEffectType.SPEED, 2);  
        if (jump) applyEffect(player, PotionEffectType.JUMP_BOOST, 3);  
    }  
}  

private void applyEffect(Player player, PotionEffectType type, int level) {  
    player.addPotionEffect(new PotionEffect(  
        type, 100, level, true, false, true  
    ));  
}  

// =====================================  
// HABILIDADES ATIVÁVEIS  
// =====================================  

@EventHandler  
public void onGemUse(PlayerInteractEvent event) {  
    if (event.getAction() != Action.RIGHT_CLICK_AIR &&  
        event.getAction() != Action.RIGHT_CLICK_BLOCK) return;  

    ItemStack item = event.getItem();  
    String gem = getGem(item);  

    if (gem == null) return;  

    event.setCancelled(true);  

    Player player = event.getPlayer();  

    if (!isValidGem(item) ||  
        !player.getUniqueId().equals(getOwner(item))) {  
        player.sendMessage("§cEsta joia não pertence a você!");  
        return;  
    }  

    if (System.currentTimeMillis() <  
        cooldowns.getOrDefault(player.getUniqueId(), 0L)) {  
        player.sendMessage("§cAguarde a recarga da joia.");  
        return;  
    }  

    switch (gem) {  
        case "Fogo":  
            Fireball fireball = player.launchProjectile(Fireball.class);  
            fireball.setIsIncendiary(true);  
            fireball.setYield(1.5f);  
            break;  

        case "Gelo":  
            Snowball snowball = player.launchProjectile(Snowball.class);  
            snowball.getPersistentDataContainer().set(  
                iceKey, PersistentDataType.BYTE, (byte) 1  
            );  
            break;  

        case "Teleporte":  
            teleportForward(player);  
            break;  

        case "Vento":  
            player.setVelocity(player.getLocation()  
                .getDirection().normalize().multi
.multiply(2.5).setY(1.2));
                break;

            case "Tamanho":
                toggleSize(player);
                break;

            default:
                return;
        }

        cooldowns.put(player.getUniqueId(),
            System.currentTimeMillis() + 3000);

        player.sendMessage("§d✦ Joia do " + gem + " ativada!");
    }

    private void teleportForward(Player player) {
        Location destination = player.getLocation().clone();
        Vector direction = destination.getDirection().normalize();

        for (int i = 0; i < 8; i++) {
            Location next = destination.clone().add(direction);

            if (!next.getBlock().isPassable() ||
                !next.clone().add(0, 1, 0).getBlock().isPassable()) {
                break;
            }

            destination = next;
        }

        player.teleport(destination);
    }

    private void toggleSize(Player player) {
        var attribute = player.getAttribute(Attribute.SCALE);

        if (attribute == null) return;

        double current = attribute.getBaseValue();
        attribute.setBaseValue(current > 1.0 ? 1.0 : 2.0);
    }

    @EventHandler
    public void onIceHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball)) return;

        Snowball snowball = (Snowball) event.getEntity();

        if (!snowball.getPersistentDataContainer().has(
            iceKey, PersistentDataType.BYTE)) return;

        if (!(event.getHitEntity() instanceof Player)) return;

        Player target = (Player) event.getHitEntity();

        target.addPotionEffect(new PotionEffect(
            PotionEffectType.SLOWNESS, 100, 4
        ));

        target.sendMessage("§bVocê foi atingido pela Joia do Gelo!");
    }

    @EventHandler
    public void onCosmicDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player)) return;

        Player player = (Player) event.getDamager();

        boolean hasStrength = false;

        for (ItemStack item : player.getInventory().getContents()) {
            if ("Forca".equals(getGem(item)) && isValidGem(item)) {
                hasStrength = true;
                break;
            }
        }

        if (hasStrength &&
            player.getInventory().getItemInMainHand().getType()
                == Material.MACE) {
            event.setDamage(event.getDamage() * 2.0);
        }
    }

    @Override
    public boolean onCommand(
        CommandSender sender,
        Command command,
        String label,
        String[] args
    ) {
        if (args.length == 0) {
            sender.sendMessage("§5§lCOSMOPRO 2.1");
            sender.sendMessage("§d/cosmo joias");
            sender.sendMessage("§d/cosmo pontos");
            sender.sendMessage("§d/cosmo ranking");
            sender.sendMessage("§d/cosmo transferir <joia> <jogador>");
            sender.sendMessage("§d/cosmo jugger iniciar");
            sender.sendMessage("§d/cosmo cacada iniciar");
            return true;
        }

        if (args[0].equalsIgnoreCase("joias")) {
            sender.sendMessage("§5§lJOIAS DO COSMO");

            for (String gem : gems) {
                sender.sendMessage("§d✦ Joia do " + gem);
            }

            return true;
        }

        if (args[0].equalsIgnoreCase("pontos")) {
            if (args.length == 1 && sender instanceof Player) {
                Player p = (Player) sender;
                sender.sendMessage("§dSeus pontos: "
                    + getPoints(p.getUniqueId()));
                sender.sendMessage("§dSeu título: " + getTitle(p));
                return true;
            }

            if (args.length == 4 &&
                args[1].equalsIgnoreCase("adicionar") &&
                sender.hasPermission("cosmopro.admin")) {
                Player target = Bukkit.getPlayerExact(args[2]);

                if (target == null) {
                    sender.sendMessage("§cJogador não encontrado.");
                    return true;
                }

                try {
                    int amount = Integer.parseInt(args[3]);
                    addPoints(target, amount);
                    sender.sendMessage("§aPontos adicionados!");
                } catch (NumberFormatException e) {
                    sender.sendMessage("§cQuantidade inválida.");
                }

                return true;
            }
        }

        if (args[0].equalsIgnoreCase("ranking")) {
            if (sender instanceof Player) {
                showRanking((Player) sender);
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("titulo") &&
            sender.hasPermission("cosmopro.admin")) {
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

            manualTitles.put(target.getUniqueId(), "§5" + title);
            saveTitles();
            updateTab();

            sender.sendMessage("§aTítulo atualizado!");
            target.sendMessage("§dSeu título agora é: §5" + title);
            return true;
        }

        if (args[0].equalsIgnoreCase("jugger") &&
            sender.hasPermission("cosmopro.admin")) {
            if (args.length >= 2 &&
                args[1].equalsIgnoreCase("iniciar")) {
                if (!juggerRunning) startJuggernaut();
                else sender.sendMessage("§cJá existe um Juggernaut ativo.");
            }

            if (args.length >= 2 &&
                args[1].equalsIgnoreCase("parar")) {
                if (juggerRunning) endJuggernaut();
            }

            return true;
        }

        if (args[0].equalsIgnoreCase("cacada") &&
            sender.hasPermission("cosmopro.admin")) {
            if (args.length >= 2 &&
                args[1].equalsIgnoreCase("iniciar")) {
                if (!huntRunning) startHunt();
                else sender.sendMessage("§cJá existe uma Caçada ativa.");
            }

            return true;
        }

        if (args[0].equalsIgnoreCase("dar") &&
            sender.hasPermission("cosmopro.admin")) {
            if (args.length < 3) {
                sender.sendMessage("§c/cosmo dar <jogador> <nome_da_joia>");
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[1]);

            if (target == null) {
                sender.sendMessage("§cJogador não encontrado.");
                return true;
            }

            String name = String.join(" ",
                Arrays.copyOfRange(args, 2, args.length))
                .replace("_", "");

            String selected = null;

            for (String gem : gems) {
                if (gem.equalsIgnoreCase(name)) {
                    selected = gem;
                    break;
                }
            }

            if (selected == null) {
                sender.sendMessage("§cJoia desconhecida.");
                return true;
            }

            if (owners.containsKey(selected)) {
                sender.sendMessage("§cEssa joia já tem um dono!");
                return true;
            }

            if (target.getInventory().firstEmpty() == -1) {
                sender.sendMessage("§cInventário do jogador cheio.");
                return true;
            }

            owners.put(selected, target.getUniqueId());

            target.getInventory().addItem(
                createGem(selected, target.getUniqueId())
            );

            saveOwners();

            sender.sendMessage("§aJoia entregue!");
            target.sendMessage("§dVocê recebeu a Joia do " + selected + "!");
            return true;
        }

        if (args[0].equalsIgnoreCase("transferir") &&
            sender instanceof Player) {
            if (args.length != 3) {
                sender.sendMessage(
                    "§c/cosmo transferir <nome_da_joia> <jogador>"
                );
                return true;
            }

            Player from = (Player) sender;
            Player to = Bukkit.getPlayerExact(args[2]);

            if (to == null) {
                sender.sendMessage("§cJogador não encontrado.");
                return true;
            }

            String name = args[1].replace("_", "");
            String selected = null;

            for (String gem : gems) {
                if (gem.equalsIgnoreCase(name)) {
                    selected = gem;
                    break;
                }
            }

            if (selected == null) {
                sender.sendMessage("§cJoia desconhecida.");
                return true;
            }

            transferGem(from, to, selected);
            return true;
        }

        sender.sendMessage("§cComando desconhecido. Use /cosmo");
        return true;
    }
                  }

