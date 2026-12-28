package com.example.silentforest;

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
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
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

import java.util.List;

public class SilentForestPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey staffKey;
    // 若你的伺服器材質包或模組對應的玉髓鋤基底不同，可修改此處 Material
    private static final Material STAFF_MATERIAL = Material.NETHERITE_HOE;
    private static final int COOLDOWN_TICKS = 10 * 20; // 10秒
    private static final double RANGE = 50.0;
    private static final double TRUE_DAMAGE = 16.0;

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

        event.setCancelled(true);

        if (player.hasCooldown(STAFF_MATERIAL)) {
            return;
        }

        // 射線檢測：尋找半徑 50 格內玩家注視的生物
        World world = player.getWorld();
        Location eyeLoc = player.getEyeLocation();
        Vector direction = eyeLoc.getDirection();

        RayTraceResult result = world.rayTraceEntities(
                eyeLoc,
                direction,
                RANGE,
                0.6, // 判定寬容度，讓遠距離更容易瞄準
                entity -> entity instanceof LivingEntity && !entity.equals(player)
        );

        if (result == null || !(result.getHitEntity() instanceof LivingEntity target)) {
            player.sendActionBar(Component.text("視線範圍內沒有可鎖定的目標", NamedTextColor.RED));
            return;
        }

        // 設定 10 秒冷卻
        player.setCooldown(STAFF_MATERIAL, COOLDOWN_TICKS);

        // 執行技能效果
        triggerAbility(player, target);
    }

    private void triggerAbility(Player caster, LivingEntity target) {
        World world = target.getWorld();
        Location originalLoc = target.getLocation().clone();

        // 1. 生成喚魔者尖刺（無原生傷害，避免重複計算或受護甲影響）
        EvokerFangs fangs = (EvokerFangs) world.spawnEntity(originalLoc, EntityType.EVOKER_FANGS);
        fangs.setOwner(caster);

        // 播放音效
        world.playSound(originalLoc, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1.2f, 0.8f);
        world.playSound(originalLoc, Sound.BLOCK_VINE_BREAK, 1.5f, 0.6f);

        // 2. 往下拖曳 1 格
        Location draggedLoc = originalLoc.clone().subtract(0, 1.0, 0);
        target.teleport(draggedLoc);
        target.setVelocity(new Vector(0, -0.5, 0));

        // 3. 造成 16 點無視盔甲傷害 (使用 OUT_OF_WORLD 傷害類型可完全無視護甲與抗性)
        DamageSource trueDamageSource = DamageSource.builder(DamageType.OUT_OF_WORLD)
                .withCausingEntity(caster)
                .withDirectEntity(fangs)
                .build();
        target.damage(TRUE_DAMAGE, trueDamageSource);

        // 4. 向下拖曳的藤蔓粒子效果（持續 10 ticks 呈現拉扯感）
        Particle.DustOptions vineDust = new Particle.DustOptions(Color.fromRGB(28, 94, 32), 1.4f);
        Particle.DustOptions darkMossDust = new Particle.DustOptions(Color.fromRGB(15, 56, 18), 1.2f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (tick >= 10 || !target.isValid()) {
                    cancel();
                    return;
                }

                double progress = tick / 10.0;
                double currentYOffset = 1.5 * (1.0 - progress);

                // 圍繞目標生成 4 條螺旋向下的藤蔓粒子
                for (int i = 0; i < 4; i++) {
                    double angle = (Math.PI / 2) * i + (progress * Math.PI);
                    double radius = 0.65;
                    double x = Math.cos(angle) * radius;
                    double z = Math.sin(angle) * radius;

                    Location particleLoc = target.getLocation().clone().add(x, currentYOffset, z);
                    world.spawnParticle(Particle.DUST, particleLoc, 2, 0.05, 0.05, 0.05, 0, vineDust);
                    if (tick % 2 == 0) {
                        world.spawnParticle(Particle.DUST, particleLoc.clone().add(0, 0.2, 0), 1, 0.05, 0.05, 0.05, 0, darkMossDust);
                        world.spawnParticle(Particle.SPORE_BLOSSOM_AIR, particleLoc, 1, 0.1, 0.1, 0.1, 0);
                    }
                }
                tick++;
            }
        }.runTaskTimer(this, 0L, 1L);
    }
}
