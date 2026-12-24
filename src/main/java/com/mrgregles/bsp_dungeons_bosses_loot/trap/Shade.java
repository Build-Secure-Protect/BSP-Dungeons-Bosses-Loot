package com.mrgregles.bsp_dungeons_bosses_loot.trap;

import com.mrgregles.bsp_dungeons_bosses_loot.BspDungeonsBossesLoot;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.CopyIndex;
import com.mrgregles.bsp_dungeons_bosses_loot.copy.DungeonCopy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * A Mirror Shade's shade (Trap Blocks brief, section 5; D120): a dark copy of the player who woke the mirror.
 * <ul>
 *   <li><b>Its look.</b> It carries copies of that player's armour and main-hand weapon <i>for show only</i>: they are
 *   kept in its synced data for the clients to draw, never in its equipment. On the server its equipment slots stay
 *   empty, so nothing (a death, a mod that takes or drops a mob's gear, a hopper, a command that reads equipment) can
 *   ever get the copies, and it cannot pick anything up.</li>
 *   <li><b>Its hit</b> is the copied weapon's attack damage, worked out as the player's own attack damage would be with
 *   it in hand (base 1 and the weapon's modifiers), or {@link #BARE_HANDED} with no weapon (D114), under its own damage
 *   type ({@link #DAMAGE_TYPE}: armour and shields count, no difficulty scaling). It has {@link #HEALTH} health and no
 *   armour of its own.</li>
 *   <li><b>It hunts</b> the player who woke it while that player is in the dungeon copy, else the nearest player in the
 *   copy; never a player in creative or spectator mode.</li>
 *   <li><b>It fades</b> after {@link #LIFE_TICKS} ticks, on death, or when its chunk unloads: it is never saved
 *   ({@link #shouldBeSaved} false, and its type is built with {@code noSave}), one kept in memory by a chunk that only
 *   stopped being tracked fades the moment it is back ({@link #onRemovedFromWorld}), and one that did not come from a
 *   mirror is refused when it would join a level ({@link ShadeEvents}).</li>
 *   <li><b>It drops nothing at all</b>, whatever kills it: no items, no equipment, no loot table, no experience, no wither
 *   rose, and Forge's drop and experience events never fire for it (and are cancelled if anything fires them).</li>
 * </ul>
 * It is no {@code Monster}, so Apotheosis gives it no gem drop or affix gear (both are for monsters), and it never goes
 * through a spawn's finalising, where Apotheosis' bosses and minibosses are chosen.
 */
public class Shade extends PathfinderMob {
    /** 20 health (D114). */
    public static final float HEALTH = 20.0F;
    /** Its hit with no weapon in hand (D114). */
    public static final double BARE_HANDED = 3.0;
    /** A player's own attack damage before a weapon's modifiers. */
    public static final double PLAYER_BASE_DAMAGE = 1.0;
    /** It lasts 60 s (D114). */
    public static final int LIFE_TICKS = 60 * 20;
    /** It looks again for whom to hunt this often. */
    public static final int HUNT_TICKS = 10;
    /** Outside every dungeon copy (only a mirror armed by a command), it hunts players this near. */
    public static final double HUNT_REACH = 24.0;
    public static final double SPEED = 0.3;
    /** A client shows the copies from half a second after it saw the shade appear (half faded in). */
    public static final int SHOW_AFTER_TICKS = 10;

    /** Its own damage type: armour and shields count; no difficulty scaling (as D147 for the Pendulum Blade). */
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE, new ResourceLocation(BspDungeonsBossesLoot.MODID, "shade"));

    /** The slots it shows a copy in: the four armour slots and the main hand. */
    public static final EquipmentSlot[] SHOWN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};
    private static final EntityDataAccessor<ItemStack> SHOW_HEAD = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> SHOW_CHEST = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> SHOW_LEGS = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> SHOW_FEET = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<ItemStack> SHOW_HAND = SynchedEntityData.defineId(Shade.class, EntityDataSerializers.ITEM_STACK);

    // server, memory only: never saved
    private boolean fromMirror;
    @Nullable
    private UUID waker;
    @Nullable
    private BlockPos mirror;
    private int copyId = -1;
    private int life;
    /** Set when it left the loaded world (its chunk unloading or no longer tracked): it fades the moment it is back. */
    private boolean lost;

    public Shade(EntityType<? extends Shade> type, Level level) {
        super(type, level);
        setCanPickUpLoot(false);
        for (EquipmentSlot slot : EquipmentSlot.values()) setDropChance(slot, 0.0F);
        xpReward = 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.ATTACK_DAMAGE, BARE_HANDED)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.ARMOR, 0.0);
    }

    /**
     * The shade the mirror whose lower half is at {@code mirror} releases for {@code waker}, standing at {@code at} and
     * facing out of the glass: not yet in the level.
     */
    @Nullable
    public static Shade fromMirror(ServerLevel level, BlockPos mirror, Direction facing, Player waker, Vec3 at) {
        Shade shade = TrapBlocks.SHADE.get().create(level);
        if (shade == null) return null;
        shade.fromMirror = true;
        shade.waker = waker.getUUID();
        shade.mirror = mirror.immutable();
        DungeonCopy copy = CopyIndex.get(level).copiesAt(mirror).stream().min(Comparator.comparingInt(DungeonCopy::id)).orElse(null);
        shade.copyId = copy == null ? -1 : copy.id();
        shade.copyLookOf(waker);
        float yaw = facing.toYRot();
        shade.moveTo(at.x, at.y, at.z, yaw, 0);
        shade.setYHeadRot(yaw);
        shade.yBodyRot = yaw;
        return shade;
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(SHOW_HEAD, ItemStack.EMPTY);
        entityData.define(SHOW_CHEST, ItemStack.EMPTY);
        entityData.define(SHOW_LEGS, ItemStack.EMPTY);
        entityData.define(SHOW_FEET, ItemStack.EMPTY);
        entityData.define(SHOW_HAND, ItemStack.EMPTY);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
    }

    // ---- the copy ------------------------------------------------------------------------------------------------

    private static EntityDataAccessor<ItemStack> shownData(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> SHOW_HEAD;
            case CHEST -> SHOW_CHEST;
            case LEGS -> SHOW_LEGS;
            case FEET -> SHOW_FEET;
            case MAINHAND -> SHOW_HAND;
            default -> null;
        };
    }

    /** Takes the look of {@code player}'s armour and main-hand weapon (single copies, for show) and the weapon's hit. */
    public void copyLookOf(Player player) {
        for (EquipmentSlot slot : SHOWN) {
            ItemStack worn = player.getItemBySlot(slot);
            entityData.set(shownData(slot), worn.isEmpty() ? ItemStack.EMPTY : worn.copyWithCount(1));
        }
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(weaponDamage(player.getMainHandItem()));
    }

    /** The copy shown in {@code slot}, or empty (the off hand is never shown). For the renderer and the GameTests. */
    public ItemStack shown(EquipmentSlot slot) {
        EntityDataAccessor<ItemStack> data = shownData(slot);
        return data == null ? ItemStack.EMPTY : entityData.get(data);
    }

    /**
     * What a player's own hit would be with {@code weapon} in the main hand (before enchantments, effects and the
     * attack cooldown): base 1 with the weapon's attack damage modifiers. With no weapon, or an item without attack
     * damage, {@link #BARE_HANDED}.
     */
    public static double weaponDamage(ItemStack weapon) {
        if (weapon.isEmpty()) return BARE_HANDED;
        Collection<AttributeModifier> mods = weapon.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE);
        if (mods.isEmpty()) return BARE_HANDED;
        double value = PLAYER_BASE_DAMAGE;
        for (AttributeModifier m : mods) if (m.getOperation() == AttributeModifier.Operation.ADDITION) value += m.getAmount();
        double base = value;
        for (AttributeModifier m : mods) if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_BASE) value += base * m.getAmount();
        for (AttributeModifier m : mods) if (m.getOperation() == AttributeModifier.Operation.MULTIPLY_TOTAL) value *= 1.0 + m.getAmount();
        return Attributes.ATTACK_DAMAGE.sanitizeValue(value);
    }

    /**
     * On a client the shade wears its copies, so the vanilla armour and held-item layers draw them, once it has half faded
     * in and until it starts to fade out or die (client/ShadeRenderer). On the server its equipment is its own and always
     * empty.
     */
    @Override
    public ItemStack getItemBySlot(EquipmentSlot slot) {
        if (level().isClientSide) {
            EntityDataAccessor<ItemStack> data = shownData(slot);
            boolean showing = tickCount >= SHOW_AFTER_TICKS && tickCount < LIFE_TICKS - SHOW_AFTER_TICKS && deathTime == 0;
            return data == null || !showing ? ItemStack.EMPTY : entityData.get(data);
        }
        return super.getItemBySlot(slot);
    }

    /** Nothing is ever put in its equipment on the server. */
    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        if (!level().isClientSide && !stack.isEmpty()) return;
        super.setItemSlot(slot, stack);
    }

    // ---- the hunt and the hit ------------------------------------------------------------------------------------

    @Override
    public void tick() {
        if (!level().isClientSide && lost) {
            discard(); // back from a chunk that unloaded or stopped being tracked: it is gone for good
            return;
        }
        super.tick();
        if (level().isClientSide) return;
        if (++life >= LIFE_TICKS) {
            fade();
            return;
        }
        if (isAlive() && (life == 1 || life % HUNT_TICKS == 0)) setTarget(chooseTarget());
    }

    /**
     * Whom it hunts: the player who woke it while they are in the copy, else the nearest player in it; never one in
     * creative or spectator mode, and none outside the copy. Reads only the level's players.
     */
    @Nullable
    public Player chooseTarget() {
        if (!(level() instanceof ServerLevel level)) return null;
        DungeonCopy copy = copyId < 0 ? null : CopyIndex.get(level).byId(copyId);
        if (copyId >= 0 && copy == null) return null; // the copy was taken away
        double reach = copy == null ? HUNT_REACH : 1024.0;
        List<Player> players = TrapNearby.players(level, position(), reach);
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player p : players) {
            if (!huntable(p) || (copy != null && !copy.contains(p.blockPosition()))) continue;
            if (p.getUUID().equals(waker)) return p;
            double d = p.distanceToSqr(this);
            if (d < best) {
                best = d;
                nearest = p;
            }
        }
        return nearest;
    }

    private static boolean huntable(Player p) {
        return p.isAlive() && !p.isCreative() && !p.isSpectator();
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target instanceof Player p && !huntable(p)) target = null;
        super.setTarget(target);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return target instanceof Player p && huntable(p) && super.canAttack(target);
    }

    public DamageSource damageSource() {
        return new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE), this);
    }

    /** Hits as the copied weapon would: its attack damage, of the shade's own type (no enchantment of the copy counts). */
    @Override
    public boolean doHurtTarget(Entity target) {
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        boolean hit = target.hurt(damageSource(), damage);
        if (hit) setLastHurtMob(target);
        return hit;
    }

    // ---- it fades, and is never kept -----------------------------------------------------------------------------

    /** Its time is up: it goes in a wisp of smoke, as it never dies. */
    public void fade() {
        if (level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.0, getZ(), 16, 0.25, 0.5, 0.25, 0.01);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, getX(), getY() + 1.0, getZ(), 24, 0.3, 0.6, 0.3, 0.02);
            level.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE, SoundSource.HOSTILE, 1.0F, 1.3F);
        }
        discard();
    }

    /**
     * Its chunk unloaded or stopped being tracked (it leaves the level's entity lookup then, so its mirror counts it
     * gone and starts its rest). A chunk that only stopped being tracked keeps its entities in memory and may come
     * back: the shade is then lost, and fades on its first tick back, before it acts.
     */
    @Override
    public void onRemovedFromWorld() {
        super.onRemovedFromWorld();
        if (!level().isClientSide && !isRemoved()) lost = true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // nothing of the copy, the waker or the mirror is ever written
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // a shade is never loaded: ShadeEvents refuses one that did not come from a mirror
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return true;
    }

    // ---- it drops nothing at all ---------------------------------------------------------------------------------

    @Override
    protected void dropAllDeathLoot(DamageSource source) {
    }

    @Override
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
    }

    @Override
    protected void dropEquipment() {
    }

    @Override
    protected void dropFromLootTable(DamageSource source, boolean recentlyHit) {
    }

    @Override
    protected void dropExperience() {
    }

    @Override
    protected void createWitherRose(@Nullable LivingEntity killer) {
    }

    @Override
    public int getExperienceReward() {
        return 0;
    }

    @Override
    public boolean shouldDropExperience() {
        return false;
    }

    @Override
    protected boolean shouldDropLoot() {
        return false;
    }

    @Override
    protected ResourceLocation getDefaultLootTable() {
        return BuiltInLootTables.EMPTY;
    }

    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public boolean wantsToPickUp(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canHoldItem(ItemStack stack) {
        return false;
    }

    // ---- sounds --------------------------------------------------------------------------------------------------

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.GLASS_BREAK;
    }

    @Override
    public SoundSource getSoundSource() {
        return SoundSource.HOSTILE;
    }

    // ---- for ShadeEvents and the GameTests ------------------------------------------------------------------------

    /** Whether a mirror made it in this server's memory: a shade from anywhere else is refused. */
    public boolean fromMirror() {
        return fromMirror;
    }

    @Nullable
    public UUID waker() {
        return waker;
    }

    @Nullable
    public BlockPos mirror() {
        return mirror;
    }

    public int life() {
        return life;
    }

    /** Test hook: how long it has lived, in ticks. */
    public void lifeForTests(int ticks) {
        life = ticks;
    }
}
