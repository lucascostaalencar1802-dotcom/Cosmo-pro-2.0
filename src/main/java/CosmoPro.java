
package br.cosmo.pro;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.bukkit.Location;

import java.util.*;

public class CosmoPro extends JavaPlugin implements Listener {

    private NamespacedKey gemKey;
    private NamespacedKey ownerKey;
    private NamespacedKey iceKey;

    private final Map<String, UUID> owners = new HashMap<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Double> originalScale = new HashMap<>();

    private final String[] gems = {
        "Forca", "Resistencia", "Vida", "Fogo",
        "Velocidade", "Pulo", "Gelo",
        "Teleporte", "Tamanho", "Vento"
    };

    @Override
    public void onEnable() {
        gemKey = new NamespacedKey(this, "cosmo_gem");
        ownerKey = new NamespacedKey(this, "cosmo_owner");
        iceKey = new NamespacedKey(this, "cosmo_ice");

        saveDefaultConfig();
        loadOwners();

        Bukkit.getPluginManager().registerEvents(this, this);

        Bukkit.getScheduler().runTaskTimer(
            this, this::applyPassivePowers, 20L, 40L
        );

        getLogger().info("CosmoPro 2.0 iniciado!");
    }

    @Override
    public void onDisable() {
        saveOwners();
        getLogger().info("CosmoPro 2.0 desligado!");
    }

    // -----------------------------
    // JOIAS
    // -----------------------------

    public ItemStack createGem(String name, UUID owner) {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();

        meta.setDisplayName(
            ChatColor.LIGHT_PURPLE + "✦ Joia do " + name
        );

        meta.setLore(Arrays.asList(
            ChatColor.GRAY + "Joia Cósmica",
            ChatColor.DARK_PURPLE + "Propriedade registrada",
            ChatColor.GRAY + "Portador: " + owner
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

        return item.getItemMeta()
            .getPersistentDataContainer()
            .get(gemKey, PersistentDataType.STRING);
    }

    private UUID getOwner(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;

        String value = item.getItemMeta()
            .getPersistentDataContainer()
            .get(ownerKey, PersistentDataType.STRING);

        if (value == null) return null;

        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private boolean isValidGem(ItemStack item) {
        String gem = getGem(item);
        UUID owner = getOwner(item);

        if (gem == null || owner == null) return false;

        return owner.equals(owners.get(gem));
    }

    // -----------------------------
    // PROPRIEDADE E TRANSFERÊNCIA
    // -----------------------------

    private void loadOwners() {
        if (!getConfig().isConfigurationSection("owners")) return;

        for (String gem : getConfig().getConfigurationSection("owners")
            .getKeys(false)) {
            String value = getConfig().getString("owners." + gem);

            try {
                owners.put(gem, UUID.fromString(value));
            } catch (Exception ignored) {
                getLogger().warning("Dono inválido da joia: " + gem);
            }
        }
    }

    private void saveOwners() {
        getConfig().set("owners", null);

        for (Map.Entry<String, UUID> entry : owners.entrySet()) {
            getConfig().set(
                "owners." + entry.getKey(),
                entry.getValue().toString()
            );
        }

        saveConfig();
    }

    private void transferGem(Player from, Player to, String gem) {
        UUID currentOwner = owners.get(gem);

        if (currentOwner == null ||
            !currentOwner.equals(from.getUniqueId())) {
            from.sendMessage("§cVocê não é o dono dessa joia.");
            return;
        }

        boolean found = false;

        for (ItemStack item : from.getInventory().getContents()) {
            if (gem.equals(getGem(item)) && isValidGem(item)) {
                ItemMeta meta = item.getItemMeta();

                meta.getPersistentDataContainer().set(
                    ownerKey,
                    PersistentDataType.STRING,
                    to.getUniqueId().toString()
                );

                item.setItemMeta(meta);
                found = true;
                break;
            }
        }

        if (!found) {
            from.sendMessage("§cSegure a joia no inventário para transferir.");
            return;
        }

        owners.put(gem, to.getUniqueId());
        saveOwners();

        from.sendMessage("§aJoia transferida para " + to.getName() + "!");
        to.sendMessage("§dVocê recebeu a Joia do " + gem + "!");
    }

    // Impede que outro jogador pegue uma joia de alguém.
    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player)) return;

        Player player = (Player) event.getEntity();
        ItemStack item = event.getItem().getItemStack();

        if (getGem(item) == null) return;

        if (!player.getUniqueId().equals(getOwner(item)) ||
            !isValidGem(item)) {
            event.setCancelled(true);
        }
    }

    // Protege joias em inventários e baús.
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

    // -----------------------------
    // PODERES PASSIVOS
    // -----------------------------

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
                    case "Forca":
                        strength = true;
                        break;
                    case "Resistencia":
                        resistance = true;
                        break;
                    case "Vida":
                        life = true;
                        break;
                    case "Velocidade":
                        speed = true;
                        break;
                    case "Pulo":
                        jump = true;
                        break;
                }
            }

            if (strength) applyEffect(player, PotionEffectType.STRENGTH, 1);
            if (resistance) applyEffect(player, PotionEffectType.RESISTANCE, 1);
            if (life) applyEffect(player, PotionEffectType.HEALTH_BOOST, 2);
            if (speed) applyEffect(player, PotionEffectType.SPEED, 2);
            if (jump) applyEffect(player, PotionEffectType.JUMP_BOOST, 3);
        }
    }

    private void applyEffect(
        Player player,
        PotionEffectType type,
        int level
    ) {
        player.addPotionEffect(new PotionEffect(
            type, 100, level, true, false, true
        ));
    }

    // -----------------------------
    // HABILIDADES ATIVÁVEIS
    // -----------------------------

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

        if (!canUse(player)) {
            player.sendMessage("§cAguarde a recarga da joia.");
            return;
        }

        switch (gem) {
            case "Fogo":
                Fireball fireball =
                    player.launchProjectile(Fireball.class);
                fireball.setIsIncendiary(true);
                fireball.setYield(1.5f);
                break;

            case "Gelo":
                Snowball snowball =
                    player.launchProjectile(Snowball.class);

                snowball.getPersistentDataContainer().set(
                    iceKey, PersistentDataType.BYTE, (byte) 1
                );
                break;

            case "Teleporte":
                teleportForward(player);
                break;

            case "Vento":
                player.setVelocity(
                    player.getLocation().getDirection()
                        .normalize().multiply(2.5).setY(1.2)
                );
                break;

            case "Tamanho":
                toggleSize(player);
                break;

            default:
                return;
        }

        cooldowns.put(
            player.getUniqueId(),
            System.currentTimeMillis() + 3000
        );

        player.sendMessage("§d✦ Joia do " + gem + " ativada!");
    }

    private boolean canUse(Player player) {
        return System.currentTimeMillis() >=
            cooldowns.getOrDefault(player.getUniqueId(), 0L);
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

        if (current > 1.0) {
            attribute.setBaseValue(1.0);
        } else {
            attribute.setBaseValue(2.0);
        }
    }

    // -----------------------------
    // JOIA DO GELO
    // -----------------------------

    @EventHandler
    public void onIceHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball)) return;

        Snowball snowball = (Snowball) event.getEntity();

        if (!snowball.getPersistentDataContainer().has(
            iceKey, PersistentDataType.BYTE
        )) return;

        if (!(event.getHitEntity() instanceof Player)) return;

        Player target = (Player) event.getHitEntity();

        target.addPotionEffect(new PotionEffect(
            PotionEffectType.SLOWNESS, 100, 4
        ));

        target.sendMessage("§bVocê foi atingido pela Joia do Gelo!");
    }

    // -----------------------------
    // JOIA DA FORÇA + CLAVA
    // -----------------------------

    @EventHandler
    public void onCosmicDamage(
        org.bukkit.event.entity.EntityDamageByEntityEvent event
    ) {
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

    // -----------------------------
    // COMANDOS
    // -----------------------------

    @Override
    public boolean onCommand(
        org.bukkit.command.CommandSender sender,
        org.bukkit.command.Command command,
        String label,
        String[] args
    ) {
        if (args.length == 0) {
            sender.sendMessage("§5§lCOSMOPRO 2.0");
            sender.sendMessage("§d/cosmo joias");
            sender.sendMessage("§d/cosmo dar <jogador> <joia>");
            sender.sendMessage("§d/cosmo transferir <joia> <jogador>");
            return true;
        }

        if (args[0].equalsIgnoreCase("joias")) {
            sender.sendMessage("§5§lJOIAS DO COSMO");

            for (String gem : gems) {
                sender.sendMessage("§d✦ Joia do " + gem);
            }

            return true;
        }

        if (args[0].equalsIgnoreCase("dar") &&
            sender.hasPermission("cosmopro.admin")) {

            if (args.length < 3) {
                sender.sendMessage(
                    "§c/cosmo dar <jogador> <nome_da_joia>"
                );
                return true;
            }

            Player target = Bukkit.getPlayerExact(args[1]);

            if (target == null) {
                sender.sendMessage("§cJogador não encontrado.");
                return true;
            }

            String name = String.join(
                " ", Arrays.copyOfRange(args, 2, args.length)
            ).replace("_", "");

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

            if (args.length < 3) {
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

            String name = String.join(
                " ", Arrays.copyOfRange(args, 1, 2)
            ).replace("_", "");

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

        return true;
    }
    }
      
