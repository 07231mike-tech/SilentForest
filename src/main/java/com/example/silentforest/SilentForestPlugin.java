package com.example.silentforest;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SilentForestPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey staffKey;
    private static final Material STAFF_MATERIAL = Material.NETHERITE_HOE;
    private static final int COOLDOWN_TICKS = 10 * 20;
    private static final int ROOT_DURATION_TICKS = 2 * 20;
    private static final double RANGE = 50.0;
    private static final double TRUE_DAMAGE = 16.0;

    // 已自動填入你的 GitHub 帳號與倉庫名稱
    private static final String GITHUB_USER = "07231mike-tech";
    private static final String GITHUB_REPO = "SilentForest";
    private static final String PACK_URL = String.join("/", "https:/", "github.com", GITHUB_USER, GITHUB_REPO, "releases", "download", "latest", "pack.zip");



    
    private byte[] packSha1 = null;
    private final Map<UUID, Long> draggedTargets = new HashMap<>();
    private final Map<UUID, Long> rootedTargets = new HashMap<>();

    @Override
    public void onEnable() {
        this.staffKey = new NamespacedKey(this, "silent_forest_staff");
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("givestaff") != null) {
            getCommand("givestaff").setExecutor(this);
        }
        fetchResourcePackHash();
    }

    private void fetchResourcePackHash() {
        getServer().getScheduler().runTaskAsynchronously(this, () -> {
            try {
                URL url = URI.create(PACK_URL).toURL();
                try (InputStream is = url.openStream()) {
                    byte[] data = is.readAllBytes();
                    MessageDigest digest = MessageDigest.getInstance("SHA-1");
                    this.packSha1 = digest.digest(data);
                    getLogger().info("成功載入 GitHub 材質包校驗碼 (SHA-1)！");
                }
            } catch (Exception e) {
                getLogger().warning("無法取得 GitHub 材質包，請確認倉庫為 Public 且已完成首次 Release 建置: " + e.getMessage());
            }
        });
    }

         @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        if (this.packSha1 != null) {
            Player player = event.getPlayer();
            // 延遲 1 秒 (20 ticks) 再疊加推送，避免被其他插件進服時的 setResourcePack 覆蓋掉
            getServer().getScheduler().runTaskLater(this, () -> {
                if (!player.isOnline()) return;
                net.kyori.adventure.resource.ResourcePackInfo packInfo = net.kyori.adventure.resource.ResourcePackInfo.resourcePackInfo()
                        .id(java.util.UUID.nameUUIDFromBytes("SilentForestStaffPack".getBytes()))
                        .uri(URI.create(PACK_URL))
                        .hash(java.util.HexFormat.of().formatHex(this.packSha1))
                        .build();

                net.kyori.adventure.resource.ResourcePackRequest request = net.kyori.adventure.resource.ResourcePackRequest.resourcePackRequest()
                        .packs(packInfo)
                        .prompt(Component.text("本伺服器使用專屬「寂滅之森」材質包，請接受以顯示法杖外觀。", NamedTextColor.GREEN))
                        .required(true)
                        .replace(false)
                        .build();

                player.sendResourcePacks(request);
            }, 20L);
        }
    }


    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("此指令僅限玩家使用。");
            return true;
        }
        player.getInventory().addItem(createStaff());
        player.sendMessage(Component.text("你獲得了 ", NamedTextColor.GREEN)
                .append(Component.text("寂滅之森", NamedTextColor.DARK_GREEN, TextDecoration.BOLD)));
        return true;
    }

    @SuppressWarnings("UnstableApiUsage")
    private ItemStack createStaff() {
        ItemStack item = new ItemStack(STAFF_MATERIAL);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text("寂滅之森", NamedTextColor.DARK_GREEN, TextDecoration.BOLD)
                    .decoration(TextDecoration.ITALIC, false));
            meta.lore(List.of(
                    Component.text("按住右鍵蓄力 0.5 秒施放", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 鎖定 50 格內注視的生物", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 召喚喚魔者尖刺將目標拖入地底 1 格並定身", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 封鎖目標的終界珍珠、鞘翅與煙火", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 造成 16 點無視盔甲傷害（冷卻 10 秒）", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(staffKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        item.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                .animation(ItemUseAnimation.BOW)
                .consumeSeconds(0.5f)
                .hasConsumeParticles(false)
                .build());

        item.setData(DataComponentTypes.ITEM_MODEL, new NamespacedKey("silentforest", "silent_forest_staff"));

        return item;
    }

    private boolean isSilentForestStaff(ItemStack item) {
        if (item == null || item.getType() != STAFF_MATERIAL || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(staffKey, PersistentDataType.BYTE);
    }

    private boolean isRooted(UUID uuid) {
        Long expireTime = rootedTargets.get(uuid);
        if (expireTime == null) return false;
        if (System.currentTimeMillis() > expireTime) {
            rootedTargets.remove(uuid);
            return false;
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();

        if (isRooted(player.getUniqueId())) {
            ItemStack usedItem = event.getItem();
            if (usedItem != null && (usedItem.getType() == Material.ENDER_PEARL || usedItem.getType() == Material.FIREWORK_ROCKET)) {
                event.setCancelled(true);
                player.sendActionBar(Component.text("你被枯藤死死纏住，無法使用珍珠或煙火！", NamedTextColor.DARK_RED));
                return;
            }
        }

        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (!isSilentForestStaff(mainHand)) return;

        if (player.hasCooldown(STAFF_MATERIAL)) {
            int remainingTicks = player.getCooldown(STAFF_MATERIAL);
            double remainingSeconds = remainingTicks / 20.0;
            player.sendActionBar(Component.text(String.format("寂滅之森冷卻中，請等待 %.1f 秒", remainingSeconds), NamedTextColor.RED));
            event.setCancelled(true);
        }
    }
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStaffChargeComplete(PlayerItemConsumeEvent event) {
        ItemStack item = event.getItem();
        if (!isSilentForestStaff(item)) return;

        event.setCancelled(true);

        Player player = event.getPlayer();
        if (player.hasCooldown(STAFF_MATERIAL)) return;

        World world = player.getWorld();
        Location eyeLoc = player.getEyeLocation();
        Vector direction = eyeLoc.getDirection();

        RayTraceResult result = world.rayTraceEntities(
                eyeLoc,
                direction,
                RANGE,
                0.7,
                entity -> entity instanceof LivingEntity && !entity.equals(player)
        );

        if (result == null || !(result.getHitEntity() instanceof LivingEntity target)) {
            player.sendActionBar(Component.text("視線範圍內沒有可鎖定的目標", NamedTextColor.GRAY));
            return;
        }

        player.setCooldown(STAFF_MATERIAL, COOLDOWN_TICKS);
        triggerAbility(player, target);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof EnderPearl pearl && pearl.getShooter() instanceof Player shooter) {
            if (isRooted(shooter.getUniqueId())) {
                event.setCancelled(true);
                shooter.sendActionBar(Component.text("你被枯藤死死纏住，無法投擲珍珠！", NamedTextColor.DARK_RED));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onToggleGlide(EntityToggleGlideEvent event) {
        if (event.isGliding() && isRooted(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    private void triggerAbility(Player caster, LivingEntity target) {
        World world = target.getWorld();
        Location originalLoc = target.getLocation().clone();

        EvokerFangs fangs = (EvokerFangs) world.spawnEntity(originalLoc, EntityType.EVOKER_FANGS);
        fangs.setOwner(caster);

        world.playSound(originalLoc, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1.3f, 0.7f);
        world.playSound(originalLoc, Sound.BLOCK_VINE_BREAK, 1.6f, 0.5f);
        world.playSound(originalLoc, Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.5f);

        long now = System.currentTimeMillis();
        draggedTargets.put(target.getUniqueId(), now);
        rootedTargets.put(target.getUniqueId(), now + (ROOT_DURATION_TICKS * 50L));

        if (target.isGliding()) {
            target.setGliding(false);
        }

        Location draggedLoc = originalLoc.clone().subtract(0, 1.0, 0);
        target.teleport(draggedLoc);
        target.setVelocity(new Vector(0, 0, 0));

        if (target instanceof Player targetPlayer) {
            targetPlayer.sendActionBar(Component.text("你被寂滅之森的枯藤拖入地底並禁錮了！", NamedTextColor.DARK_RED));
        }

        DamageSource trueDamageSource = DamageSource.builder(DamageType.OUT_OF_WORLD)
                .withCausingEntity(caster)
                .withDirectEntity(fangs)
                .build();
        target.damage(TRUE_DAMAGE, trueDamageSource);

        Particle.DustOptions vineBright = new Particle.DustOptions(Color.fromRGB(34, 139, 34), 1.6f);
        Particle.DustOptions vineDark = new Particle.DustOptions(Color.fromRGB(12, 59, 18), 1.8f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (tick >= ROOT_DURATION_TICKS || !target.isValid() || target.isDead()) {
                    rootedTargets.remove(target.getUniqueId());
                    cancel();
                    return;
                }

                Location lockLoc = draggedLoc.clone();
                lockLoc.setYaw(target.getLocation().getYaw());
                lockLoc.setPitch(target.getLocation().getPitch());
                target.teleport(lockLoc);
                target.setVelocity(new Vector(0, 0, 0));
                if (target.isGliding()) {
                    target.setGliding(false);
                }

                double dragProgress = Math.min(1.0, (double) tick / 15.0);
                double topY = originalLoc.getY() + 2.2 * (1.0 - dragProgress) + 0.3;
                double bottomY = originalLoc.getY() - 1.2;

                int vineCount = 8;
                double radius = 0.75 * (1.0 - dragProgress * 0.25);

                for (int i = 0; i < vineCount; i++) {
                    double angle = (2 * Math.PI / vineCount) * i + (tick * 0.1);
                    double x = Math.cos(angle) * radius;
                    double z = Math.sin(angle) * radius;

                    for (double y = bottomY; y <= topY; y += 0.3) {
                        Location pLoc = new Location(world, originalLoc.getX() + x, y, originalLoc.getZ() + z);
                        Particle.DustOptions color = ((int) (y * 4) % 2 == 0) ? vineBright : vineDark;
                        world.spawnParticle(Particle.DUST, pLoc, 1, 0.02, 0.02, 0.02, 0, color);
                    }
                }

                if (tick < 15) {
                    world.spawnParticle(Particle.BLOCK_CRUMBLE, originalLoc, 6, 0.5, 0.1, 0.5, 0.05, Material.MOSS_BLOCK.createBlockData());
                }

                tick++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        rootedTargets.remove(victim.getUniqueId());
        Long hitTime = draggedTargets.remove(victim.getUniqueId());

        if (hitTime != null && (System.currentTimeMillis() - hitTime) <= 4000) {
            event.deathMessage(Component.text(victim.getName() + " 被拖入地獄了", NamedTextColor.DARK_RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) return;

        LivingEntity victim = event.getEntity();
        rootedTargets.remove(victim.getUniqueId());
        Long hitTime = draggedTargets.remove(victim.getUniqueId());

        if (hitTime != null && (System.currentTimeMillis() - hitTime) <= 4000) {
            Component nameComp = victim.customName() != null
                    ? victim.customName()
                    : Component.translatable(victim.getType().translationKey());
            Component msg = nameComp.color(NamedTextColor.DARK_RED)
                    .append(Component.text(" 被拖入地獄了", NamedTextColor.DARK_RED));
            getServer().broadcast(msg);
        }
    }
}
