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
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SilentForestPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey staffKey;
    private static final Material STAFF_MATERIAL = Material.NETHERITE_HOE;
    private static final int COOLDOWN_TICKS = 10 * 20;
    private static final double RANGE = 50.0;
    private static final double TRUE_DAMAGE = 16.0;

    private final Map<UUID, Long> draggedTargets = new HashMap<>();

    @Override
    public void onEnable() {
        this.staffKey = new NamespacedKey(this, "silent_forest_staff");
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("givestaff") != null) {
            getCommand("givestaff").setExecutor(this);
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
                    Component.text("右鍵施放：喚醒森林深處的枯藤", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 鎖定 50 格內注視的生物", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 召喚喚魔者尖刺將目標向下拖曳 1 格", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false),
                    Component.text("• 造成 16 點無視盔甲傷害（冷卻 10 秒）", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false)
            ));
            meta.getPersistentDataContainer().set(staffKey, PersistentDataType.BYTE, (byte) 1);
            item.setItemMeta(meta);
        }

        item.setData(DataComponentTypes.CONSUMABLE, Consumable.consumable()
                .animation(ItemUseAnimation.BOW)
                .consumeSeconds(999999f)
                .hasConsumeParticles(false)
                .build());

        return item;
    }

    private boolean isSilentForestStaff(ItemStack item) {
        if (item == null || item.getType() != STAFF_MATERIAL || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(staffKey, PersistentDataType.BYTE);
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!isSilentForestStaff(item)) return;

        if (player.hasCooldown(STAFF_MATERIAL)) {
            int remainingTicks = player.getCooldown(STAFF_MATERIAL);
            double remainingSeconds = remainingTicks / 20.0;
            player.sendActionBar(Component.text(String.format("寂滅之森冷卻中，請等待 %.1f 秒", remainingSeconds), NamedTextColor.RED));
            event.setCancelled(true);
            return;
        }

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

    private void triggerAbility(Player caster, LivingEntity target) {
        World world = target.getWorld();
        Location originalLoc = target.getLocation().clone();

        EvokerFangs fangs = (EvokerFangs) world.spawnEntity(originalLoc, EntityType.EVOKER_FANGS);
        fangs.setOwner(caster);

        world.playSound(originalLoc, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1.3f, 0.7f);
        world.playSound(originalLoc, Sound.BLOCK_VINE_BREAK, 1.6f, 0.5f);
        world.playSound(originalLoc, Sound.ENTITY_WITHER_SPAWN, 0.4f, 1.5f);

        draggedTargets.put(target.getUniqueId(), System.currentTimeMillis());

        Location draggedLoc = originalLoc.clone().subtract(0, 1.0, 0);
        target.teleport(draggedLoc);
        target.setVelocity(new Vector(0, -0.8, 0));

        DamageSource trueDamageSource = DamageSource.builder(DamageType.OUT_OF_WORLD)
                .withCausingEntity(caster)
                .withDirectEntity(fangs)
                .build();
        target.damage(TRUE_DAMAGE, trueDamageSource);

        Particle.DustOptions vineBright = new Particle.DustOptions(Color.fromRGB(34, 139, 34), 1.6f);
        Particle.DustOptions vineDark = new Particle.DustOptions(Color.fromRGB(12, 59, 18), 1.8f);

        new BukkitRunnable() {
            int tick = 0;
            final int maxTicks = 15;

            @Override
            public void run() {
                if (tick >= maxTicks) {
                    cancel();
                    return;
                }

                double progress = (double) tick / maxTicks;
                double topY = originalLoc.getY() + 2.2 * (1.0 - progress);
                double bottomY = originalLoc.getY() - 1.2;

                int vineCount = 8;
                double radius = 0.75 * (1.0 - progress * 0.3);

                for (int i = 0; i < vineCount; i++) {
                    double angle = (2 * Math.PI / vineCount) * i + (progress * 1.5);
                    double x = Math.cos(angle) * radius;
                    double z = Math.sin(angle) * radius;

                    for (double y = bottomY; y <= topY; y += 0.25) {
                        Location pLoc = new Location(world, originalLoc.getX() + x, y, originalLoc.getZ() + z);
                        Particle.DustOptions color = ((int) (y * 4) % 2 == 0) ? vineBright : vineDark;
                        world.spawnParticle(Particle.DUST, pLoc, 1, 0.02, 0.02, 0.02, 0, color);
                    }
                }

                world.spawnParticle(Particle.BLOCK_CRUMBLE, originalLoc, 8, 0.5, 0.1, 0.5, 0.05, Material.MOSS_BLOCK.createBlockData());
                tick++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Long hitTime = draggedTargets.remove(victim.getUniqueId());

        if (hitTime != null && (System.currentTimeMillis() - hitTime) <= 3000) {
            event.deathMessage(Component.text(victim.getName() + " 被拖入地獄了", NamedTextColor.DARK_RED));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity() instanceof Player) return;

        LivingEntity victim = event.getEntity();
        Long hitTime = draggedTargets.remove(victim.getUniqueId());

        if (hitTime != null && (System.currentTimeMillis() - hitTime) <= 3000) {
            Component nameComp = victim.customName() != null
                    ? victim.customName()
                    : Component.translatable(victim.getType().translationKey());
            Component msg = nameComp.color(NamedTextColor.DARK_RED)
                    .append(Component.text(" 被拖入地獄了", NamedTextColor.DARK_RED));
            getServer().broadcast(msg);
        }
    }
}

