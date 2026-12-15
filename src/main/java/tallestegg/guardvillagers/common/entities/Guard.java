package tallestegg.guardvillagers.common.entities;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TimeUtil;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.ResetUniversalAngerTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.gossip.GossipContainer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.KineticWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import tallestegg.guardvillagers.GuardEntityType;
import tallestegg.guardvillagers.GuardVillagers;
import tallestegg.guardvillagers.client.GuardSounds;
import tallestegg.guardvillagers.configuration.GuardConfig;
import tallestegg.guardvillagers.loot_tables.GuardLootTables;
import tallestegg.guardvillagers.networking.GuardOpenInventoryPacket;

import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Predicate;

public class Guard extends PathfinderMob implements CrossbowAttackMob, RangedAttackMob, ReputationEventHandler, NeutralMob {
    private static final AttributeModifier USE_ITEM_SPEED_PENALTY = new AttributeModifier(Identifier.fromNamespaceAndPath(GuardVillagers.MODID, "item_slow_down"), -0.25D, AttributeModifier.Operation.ADD_VALUE);
    private static final EntityDataAccessor<Optional<BlockPos>> GUARD_POS = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
    private static final EntityDataAccessor<Boolean> PATROLLING = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> GUARD_VARIANT = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> RUNNING_TO_EAT = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_CHARGING_STATE = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> KICKING = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FOLLOWING = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.BOOLEAN);
    private static final Map<Pose, EntityDimensions> SIZE_BY_POSE = ImmutableMap.<Pose, EntityDimensions>builder().put(Pose.SLEEPING, SLEEPING_DIMENSIONS).put(Pose.FALL_FLYING, EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.4F)).put(Pose.SWIMMING, EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.4F)).put(Pose.SPIN_ATTACK, EntityDimensions.scalable(0.6F, 0.6F).withEyeHeight(0.4F)).put(Pose.CROUCHING, EntityDimensions.scalable(0.6F, 1.5F).withEyeHeight(1.27F).withAttachments(EntityAttachments.builder().attach(EntityAttachment.VEHICLE, new Vec3(0.0, 0.6, 0.0)))).put(Pose.DYING, EntityDimensions.fixed(0.2F, 0.2F).withEyeHeight(1.62F)).build();
    private final GossipContainer gossips = new GossipContainer();
    public long lastGossipTime;
    public long lastGossipDecayTime;
    public SimpleContainer guardInventory = new SimpleContainer(6);
    public int kickTicks;
    public int shieldCoolDown;
    public int kickCoolDown;
    public boolean interacting;
    protected boolean spawnWithArmor;
    @Nullable
    private UUID ownerId;
    @Nullable
    private EntityReference<LivingEntity> persistentAngerTarget;
    private static final EntityDataAccessor<Long> DATA_ANGER_END_TIME = SynchedEntityData.defineId(Guard.class, EntityDataSerializers.LONG);
    private static final UniformInt PERSISTENT_ANGER_TIME = TimeUtil.rangeOfSeconds(20, 39);
    private static final AttributeModifier HORSE_SPEED_COMPENSATOR = new AttributeModifier(Identifier.fromNamespaceAndPath(GuardVillagers.MODID, "horse_speed_compensator"), 1.5F, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    public Guard(EntityType<? extends Guard> type, Level world) {
        super(type, world);
        this.setPersistenceRequired();
        if (GuardConfig.COMMON.GuardsOpenDoors.get()) this.getNavigation().setCanOpenDoors(true);
        this.setPathfindingMalus(PathType.POWDER_SNOW, -1.0F);
        this.setPathfindingMalus(PathType.ON_TOP_OF_POWDER_SNOW, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGING_IN_NEIGHBOR, -1.0F);
        this.setPathfindingMalus(PathType.DAMAGING, -1.0F);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GuardGroundPathNavigation(this, level);
    }

    public static String getVariantFromBiome(LevelAccessor world, BlockPos pos) {
        ResourceKey<VillagerType> type = VillagerType.byBiome(world.getBiome(pos));
        return GuardVillagers.removeModIdFromVillagerType(type.identifier().toString());
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, GuardConfig.STARTUP.healthModifier.get()).add(Attributes.MOVEMENT_SPEED, GuardConfig.STARTUP.speedModifier.get()).add(Attributes.ATTACK_DAMAGE, 1.0D).add(Attributes.FOLLOW_RANGE, GuardConfig.STARTUP.followRangeModifier.get());
    }

    @Override
    public SpawnGroupData finalizeSpawn(@NotNull ServerLevelAccessor worldIn, @NotNull DifficultyInstance difficultyIn, @NotNull EntitySpawnReason reason, @Nullable SpawnGroupData spawnDataIn) {
        this.setPersistenceRequired();
        String type = getVariantFromBiome(level(), this.blockPosition());
        this.setVariant(type);
        RandomSource randomsource = worldIn.getRandom();
        this.populateDefaultEquipmentSlots(randomsource, difficultyIn);
        return super.finalizeSpawn(worldIn, difficultyIn, reason, spawnDataIn);
    }

    @Override
    protected void doPush(@NotNull Entity entityIn) {
        if (entityIn instanceof PathfinderMob living) {
            boolean attackTargets = living.getTarget() instanceof Villager || living.getTarget() instanceof IronGolem || living.getTarget() instanceof Guard;
            if (attackTargets) this.setTarget(living);
        }
        super.doPush(entityIn);
    }

    @Nullable
    public BlockPos getPatrolPos() {
        return this.entityData.get(GUARD_POS).orElse(null);
    }

    public void setPatrolPos(BlockPos position) {
        this.entityData.set(GUARD_POS, Optional.ofNullable(position));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return GuardSounds.GUARD_AMBIENT.value();
    }

    @Override
    protected SoundEvent getHurtSound(@NotNull DamageSource damageSourceIn) {
        return GuardSounds.GUARD_HURT.value();
    }

    @Override
    protected SoundEvent getDeathSound() {
        return GuardSounds.GUARD_DEATH.value();
    }

    @Override
    protected void dropCustomDeathLoot(@NotNull ServerLevel level, @NotNull DamageSource source, boolean recentlyHitIn) {
        for (int i = 0; i < this.guardInventory.getContainerSize(); ++i) {
            ItemStack itemstack = this.guardInventory.getItem(i);
            RandomSource randomsource = level().getRandom();
            if (!itemstack.isEmpty() && !EnchantmentHelper.has(itemstack, EnchantmentEffectComponents.PREVENT_EQUIPMENT_DROP) && randomsource.nextFloat() < GuardConfig.COMMON.chanceToDropEquipment.get().floatValue())
                if (this.level() instanceof ServerLevel serverLevel) {
                    this.spawnAtLocation(serverLevel, itemstack);
                }
        }
    }

    @Override
    public void readAdditionalSaveData(@NotNull ValueInput input) {
        super.readAdditionalSaveData(input);
        String owner = input.getStringOr("Owner", "");
        if (!owner.isEmpty()) {
            try {
                this.setOwnerId(UUID.fromString(owner));
            } catch (Throwable t) {
                this.setOwnerId(null);
            }
        }
        this.kickTicks = input.getIntOr("KickTicks", 0);
        this.setFollowing(input.getBooleanOr("Following", false));
        this.interacting = input.getBooleanOr("Interacting", false);
        this.setPatrolling(input.getBooleanOr("Patrolling", false));
        this.shieldCoolDown = input.getIntOr("ShieldCooldown", 0);
        this.kickCoolDown = input.getIntOr("KickCooldown", 0);
        this.lastGossipDecayTime = input.getLongOr("LastGossipDecay", 0L);
        this.lastGossipTime = input.getLongOr("LastGossipTime", 0L);
        this.spawnWithArmor = input.getBooleanOr("SpawnWithArmor", false);
        input.getString("Variant").ifPresent(v -> this.setVariant(v));
        var optX = input.getInt("PatrolPosX");
        var optY = input.getInt("PatrolPosY");
        var optZ = input.getInt("PatrolPosZ");
        if (optX.isPresent() && optY.isPresent() && optZ.isPresent()) {
            this.entityData.set(GUARD_POS, Optional.of(new BlockPos(optX.get(), optY.get(), optZ.get())));
        }
        for (ItemStackWithSlot itemstackwithslot : input.listOrEmpty("Inventory", ItemStackWithSlot.CODEC)) {
            if (itemstackwithslot.isValidInContainer(this.guardInventory.getContainerSize())) {
                this.guardInventory.setItem(itemstackwithslot.slot(), itemstackwithslot.stack());
            }
        }
        if (input.keySet().contains("equipment")) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || slot.getType() == EquipmentSlot.Type.HAND) {
                    ItemStack stackFromslot = input.read("equipment", EntityEquipment.CODEC).get().get(slot);
                    this.guardInventory.setItem(Guard.slotToInventoryIndex(slot), stackFromslot);
                }
            }
        }
        this.gossips.clear();
        input.read("Gossips", GossipContainer.CODEC).ifPresent(this.gossips::putAll);
        this.readPersistentAngerSaveData(this.level(), input);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        this.addPersistentAngerSaveData(output);
        output.putString("Variant", this.getVariant());
        output.putInt("KickTicks", this.kickTicks);
        output.putInt("ShieldCooldown", this.shieldCoolDown);
        output.putInt("KickCooldown", this.kickCoolDown);
        output.putBoolean("Following", this.isFollowing());
        output.putBoolean("Interacting", this.interacting);
        output.putBoolean("Patrolling", this.isPatrolling());
        output.putBoolean("SpawnWithArmor", this.spawnWithArmor);
        output.putLong("LastGossipTime", this.lastGossipTime);
        output.putLong("LastGossipDecay", this.lastGossipDecayTime);
        output.store("Gossips", GossipContainer.CODEC, this.gossips);
        java.util.UUID owner = this.getOwnerId();
        if (owner != null) {
            output.putString("Owner", owner.toString());
        }
        var patrol = this.getPatrolPos();
        if (patrol != null) {
            output.putInt("PatrolPosX", patrol.getX());
            output.putInt("PatrolPosY", patrol.getY());
            output.putInt("PatrolPosZ", patrol.getZ());
        }
        ValueOutput.TypedOutputList<ItemStackWithSlot> typedoutputlist = output.list("Inventory", ItemStackWithSlot.CODEC);
        for (int i = 0; i < this.guardInventory.getContainerSize(); i++) {
            ItemStack itemstack = this.guardInventory.getItem(i);
            if (!itemstack.isEmpty()) {
                typedoutputlist.add(new ItemStackWithSlot(i, itemstack));
            }
        }
    }

    public static int slotToInventoryIndex(EquipmentSlot slot) {
        return switch (slot) {
            case CHEST -> 1;
            case FEET -> 3;
            case LEGS -> 2;
            case HEAD -> 0;
            case MAINHAND -> 5;
            case OFFHAND -> 4;
            default -> 0;
        };
    }

    private void maybeDecayGossip() {
        long i = level().getGameTime();
        if (this.lastGossipDecayTime == 0L) {
            this.lastGossipDecayTime = i;
        } else if (i >= this.lastGossipDecayTime + 24000L) {
            this.gossips.decay();
            this.lastGossipDecayTime = i;
        }
    }

    @Override
    protected void completeUsingItem() {
        if (!this.isUsingItem()) {
            return;
        }
        InteractionHand hand = this.getUsedItemHand();
        if (!this.useItem.equals(this.getItemInHand(hand))) {
            this.releaseUsingItem();
            return;
        }

        if (this.useItem.isEmpty()) {
            return;
        }
        ItemStack consumedStack = this.useItem.copy();
        if (Guard.isConsumable(consumedStack)) {
            FoodProperties food = consumedStack.get(DataComponents.FOOD);
            if (food != null) {
                this.heal((float) food.nutrition());
            }
        }
        ItemStack result = EventHooks.onItemUseFinish(this, consumedStack, this.getUseItemRemainingTicks(), this.useItem.finishUsingItem(this.level(), this));
        if (result != this.useItem) {
            this.setItemInHand(hand, result);
        }
        if (this.useItem.getUseAnimation() != ItemUseAnimation.EAT) {
            this.useItem.shrink(1);
        }
        this.stopUsingItem();
    }

    @Override
    public @NotNull ItemStack getItemBySlot(EquipmentSlot pSlot) {
        if (this.guardInventory == null) {
            return ItemStack.EMPTY;
        } else {
            return switch (pSlot) {
                case HEAD -> this.guardInventory.getItem(0);
                case CHEST -> this.guardInventory.getItem(1);
                case LEGS -> this.guardInventory.getItem(2);
                case FEET -> this.guardInventory.getItem(3);
                case OFFHAND -> this.guardInventory.getItem(4);
                case MAINHAND -> this.guardInventory.getItem(5);
                default -> ItemStack.EMPTY;
            };
        }
    }

    public GossipContainer getGossips() {
        return this.gossips;
    }

    public int getPlayerReputation(Player player) {
        return this.gossips.getReputation(player.getUUID(), (gossipType) -> true);
    }

    @Nullable
    public LivingEntity getOwner() {
        try {
            UUID uuid = this.getOwnerId();
            boolean heroOfTheVillage = uuid != null && level().getPlayerByUUID(uuid) != null && Objects.requireNonNull(level().getPlayerByUUID(uuid)).hasEffect(MobEffects.HERO_OF_THE_VILLAGE);
            return uuid == null || (level().getPlayerByUUID(uuid) != null && (!heroOfTheVillage && GuardConfig.COMMON.followHero.get()) || !GuardConfig.COMMON.followHero.get() && level().getPlayerByUUID(uuid) == null) ? null : level().getPlayerByUUID(uuid);
        } catch (IllegalArgumentException illegalargumentexception) {
            return null;
        }
    }

    public boolean isOwner(LivingEntity entityIn) {
        return entityIn == this.getOwner();
    }

    @Nullable
    public UUID getOwnerId() {
        return this.ownerId;
    }

    public void setOwnerId(@Nullable UUID id) {
        this.ownerId = id;
    }

    @Override
    public boolean doHurtTarget(@NotNull ServerLevel level, @NotNull Entity target) {
        if (this.isKicking()) {
            ((LivingEntity) target).knockback(1.0F, Mth.sin(this.getYRot() * ((float) Math.PI / 180F)), (-Mth.cos(this.getYRot() * ((float) Math.PI / 180F))), this.damageSources().generic(), 1.0F);
            this.kickTicks = 10;
            level().broadcastEntityEvent(this, (byte) 4);
            this.lookAt(target, 90.0F, 90.0F);
        }
        ItemStack hand = this.getMainHandItem();
        this.damageGuardItem(1, EquipmentSlot.MAINHAND, hand);
        return super.doHurtTarget((ServerLevel) level(), getTarget());
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            this.kickTicks = 10;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public boolean isImmobile() {
        return this.interacting || super.isImmobile();
    }

    @Override
    public void die(@NotNull DamageSource source) {
        if (GuardConfig.COMMON.convertGuardOnDeath.get() && (level().getDifficulty() == Difficulty.NORMAL || level().getDifficulty() == Difficulty.HARD) && source.getEntity() instanceof Zombie && EventHooks.canLivingConvert((LivingEntity) source.getEntity(), EntityTypes.ZOMBIE_VILLAGER, (timer) -> {
        })) {
            if (this.level() instanceof ServerLevel serverLevel) {
                if (level().getDifficulty() != Difficulty.HARD && this.random.nextBoolean()) {
                    super.die(source);
                    return;
                }

                ZombieVillager zombieguard = EntityTypes.ZOMBIE_VILLAGER.create(serverLevel, EntitySpawnReason.CONVERSION);
                if (zombieguard == null) {
                    super.die(source);
                    return;
                }
                zombieguard.copyPosition(this);
                zombieguard.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(zombieguard.blockPosition()), EntitySpawnReason.CONVERSION, null);
                zombieguard.setNoAi(this.isNoAi());
                zombieguard.setCustomName(this.getCustomName());
                zombieguard.setCustomNameVisible(this.isCustomNameVisible());
                zombieguard.setPersistenceRequired();

                for (EquipmentSlot slot : EquipmentSlot.values()) {
                    ItemStack stack = this.getItemBySlot(slot);
                    if (!stack.isEmpty()) {
                        zombieguard.setItemSlot(slot, stack.copy());
                    }
                }

                if (!this.isSilent()) {
                    level().levelEvent(null, 1026, this.blockPosition(), 0);
                }

                serverLevel.addFreshEntityWithPassengers(zombieguard);

                this.discard();
                return;
            }
        }

        super.die(source);
        net.minecraft.network.chat.Component deathMessage = this.getCombatTracker().getDeathMessage();
        if (this.dead)
            if (this.level() instanceof ServerLevel serverLevel
                    && serverLevel.getGameRules().get(GameRules.SHOW_DEATH_MESSAGES)
                    && this.getOwner() instanceof ServerPlayer serverPlayer) {
                serverPlayer.sendSystemMessage(deathMessage);
            }
    }

    @Override
    public void aiStep() {
        if (this.kickTicks > 0) --this.kickTicks;
        if (this.kickCoolDown > 0) --this.kickCoolDown;
        if (this.shieldCoolDown > 0) --this.shieldCoolDown;
        if (this.getHealth() < this.getMaxHealth() && this.tickCount % 200 == 0) {
            this.heal(GuardConfig.COMMON.amountOfHealthRegenerated.get().floatValue());
        }
        if (spawnWithArmor) {
            getItemsFromLootTable(this);
            this.spawnWithArmor = false;
        }
        super.aiStep();
    }

    @Override
    public void tick() {
        this.maybeDecayGossip();
        super.tick();
    }

    @Override
    public @NotNull EntityDimensions getDefaultDimensions(@NotNull Pose pose) {
        return SIZE_BY_POSE.getOrDefault(pose, EntityDimensions.scalable(0.6F, 1.95F));
    }

    @Override
    protected void blockUsingItem(ServerLevel level, LivingEntity attacker, DamageSource source, float damage, boolean fullyBlocked) {
        super.blockUsingItem(level, attacker, source, damage, fullyBlocked);
        this.playSound(SoundEvents.SHIELD_BLOCK.value(), 1.0F, 1.0F);
        ItemStack blocking = this.getItemBlockingWith();
        if (blocking.isEmpty()) return;
        BlocksAttacks blocksAttacks = blocking.get(DataComponents.BLOCKS_ATTACKS);
        if (blocksAttacks == null) return;
        float disableSeconds = attacker.getSecondsToDisableBlocking();
        if (disableSeconds <= 0.0F) return;
        float scale = blocksAttacks.disableCooldownScale();
        if (scale <= 0.0F) return;
        int disableTicks = Mth.ceil(disableSeconds * 20.0F * scale);
        this.disableShieldFor(disableTicks);
    }

    public void disableShieldFor(int ticks) {
        this.shieldCoolDown = ticks;
        this.stopUsingItem();
        this.level().broadcastEntityEvent(this, (byte) 30);
    }

    public static boolean isActivelyBlocking(LivingEntity e) {
        if (!e.isBlocking()) return false;
        ItemStack blocking = e.getItemBlockingWith();
        return !blocking.isEmpty() && blocking.has(DataComponents.BLOCKS_ATTACKS);
    }

    @Override
    public void startUsingItem(@NotNull InteractionHand hand) {
        super.startUsingItem(hand);
        ItemStack itemstack = this.getItemInHand(hand);
        if (!itemstack.isEmpty() && itemstack.has(DataComponents.BLOCKS_ATTACKS)) {
            AttributeInstance modifiableattributeinstance = this.getAttribute(Attributes.MOVEMENT_SPEED);
            assert modifiableattributeinstance != null;
            modifiableattributeinstance.removeModifier(USE_ITEM_SPEED_PENALTY);
            modifiableattributeinstance.addTransientModifier(USE_ITEM_SPEED_PENALTY);
        }
    }

    @Override
    public boolean startRiding(Entity vehicle, boolean force, boolean sendGameEvent) {
        if (vehicle instanceof LivingEntity living)
            living.getAttribute(Attributes.MOVEMENT_SPEED).addOrUpdateTransientModifier(HORSE_SPEED_COMPENSATOR);
        return super.startRiding(vehicle, force, sendGameEvent);
    }

    @Override
    public void stopRiding() {
        Entity entity = this.getVehicle();
        if (entity instanceof LivingEntity living)
            living.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(HORSE_SPEED_COMPENSATOR);
        super.stopRiding();
    }


    @Override
    public void stopUsingItem() {
        super.stopUsingItem();
        if (this.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(USE_ITEM_SPEED_PENALTY.id()))
            this.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(USE_ITEM_SPEED_PENALTY);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(GUARD_VARIANT, "plains");
        data.define(DATA_CHARGING_STATE, false);
        data.define(KICKING, false);
        data.define(FOLLOWING, false);
        data.define(GUARD_POS, Optional.empty());
        data.define(PATROLLING, false);
        data.define(RUNNING_TO_EAT, false);
        data.define(DATA_ANGER_END_TIME, -1L);
    }

    public void setChargingCrossbow(boolean charging) {
        this.entityData.set(DATA_CHARGING_STATE, charging);
    }

    public boolean isKicking() {
        return this.entityData.get(KICKING);
    }

    public void setKicking(boolean kicking) {
        this.entityData.set(KICKING, kicking);
    }

    @Override
    protected void populateDefaultEquipmentSlots(RandomSource source, DifficultyInstance instance) {
        this.spawnWithArmor = true;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new KickGoal(this));
        this.goalSelector.addGoal(0, new GuardEatFoodGoal(this));
        this.goalSelector.addGoal(0, new RaiseShieldGoal(this));
        this.goalSelector.addGoal(1, new GuardRunToEatGoal(this));
        this.goalSelector.addGoal(3, new RangedCrossbowAttackPassiveGoal<>(this, 1.0D, GuardConfig.COMMON.guardCrossbowAttackRadius.get().floatValue()));
        this.goalSelector.addGoal(3, new PassiveMobSpearUseGoal<>(this, 0.7D, 0.8D, 10.0F, 2.0F));
        this.goalSelector.addGoal(3, new GuardBowAttack(this, 0.5D, 20, 15.0F));
        //if (ModList.get().isLoaded("musketmod"))
        // this.goalSelector.addGoal(3, new ModCompat.UseMusketGoal(this, 20, 15.0F));
        this.goalSelector.addGoal(3, new GuardMeleeGoal(this, 1.0D, true));
        this.goalSelector.addGoal(4, new FollowHeroGoal(this, 0.8F, 10.0F, 4.0F));
        if (GuardConfig.COMMON.GuardsRunFromPolarBears.get())
            this.goalSelector.addGoal(4, new AvoidEntityGoal<>(this, PolarBear.class, 12.0F, 1.0D, 1.2D));
        this.goalSelector.addGoal(4, new MoveBackToVillageGoal(this, 0.5D, false));
        if (GuardConfig.COMMON.GuardsOpenDoors.get())
            this.goalSelector.addGoal(4, new GuardInteractDoorGoal(this, true));
        if (GuardConfig.COMMON.GuardFormation.get())
            this.goalSelector.addGoal(6, new FollowShieldGuards(this)); // phalanx
        this.goalSelector.addGoal(3, new WalkBackToCheckPointGoal(this, 0.5D));
        if (GuardConfig.COMMON.guardPatrolAroundVillageWorkstations.get())
            this.goalSelector.addGoal(5, new GolemRandomStrollInVillageGoal(this, 0.5D));
        if (GuardConfig.COMMON.guardPatrolVillageAi.get())
            this.goalSelector.addGoal(5, new MoveThroughVillageGoal(this, 0.5D, false, 4, () -> false));
        this.goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.5D));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, AbstractVillager.class, 8.0F));
        this.goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(8, new GuardLookAtAndStopMovingWhenBeingTheInteractionTarget(this));
        if (GuardConfig.COMMON.guardSinkToFightUnderWater.get()) {
            this.goalSelector.addGoal(10, new FloatGoal(this));
            this.goalSelector.addGoal(10, new SinkWhenFightingUnderWaterMobGoal(this));
        } else {
            this.goalSelector.addGoal(10, new FloatGoal(this));
        }
        this.targetSelector.addGoal(2, (new HurtByTargetGoal(this, Guard.class, IronGolem.class)).setAlertOthers());
        this.targetSelector.addGoal(3, new HeroHurtByTargetGoal(this));
        this.targetSelector.addGoal(3, new HeroHurtTargetGoal(this));
        this.targetSelector.addGoal(5, new DefendVillageGuardGoal(this));
        if (GuardConfig.COMMON.AttackAllMobs.get()) {
            this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Mob.class, 5, true, true, (mob, serverLevel) -> mob instanceof Enemy && !GuardConfig.COMMON.MobBlackList.get().contains(mob.getEncodeId())));
        } else {
            this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Ravager.class, true)); // To make witches and ravagers have a priority than other mobs this has to be done
            this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Witch.class, true));
            this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Raider.class, true));
            this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, Zombie.class, true, (target, serverLevel) -> !(target instanceof ZombifiedPiglin)));
        }
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false, this::isAngryAt));
        this.targetSelector.addGoal(5, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 5, true, true, (mob, serverLevel) -> GuardConfig.COMMON.MobWhiteList.get().contains(mob.getEncodeId())));
        this.targetSelector.addGoal(8, new ResetUniversalAngerTargetGoal<>(this, true));
    }

    @Override
    public boolean mayBeLeashed() {
        return false;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        this.shieldCoolDown = 8;
        if (this.getMainHandItem().getItem() instanceof CrossbowItem) this.performCrossbowAttack(this, 1.6F);
        if (this.getMainHandItem().getItem() instanceof BowItem) {
            ItemStack hand = this.getMainHandItem();
            ItemStack itemstack = this.getProjectile(hand);
            AbstractArrow abstractarrowentity = ProjectileUtil.getMobArrow(this, itemstack, distanceFactor, hand);
            abstractarrowentity = ((BowItem) this.getMainHandItem().getItem()).customArrow(abstractarrowentity, itemstack, hand);
            double d0 = target.getX() - this.getX();
            double d1 = target.getY(0.3333333333333333D) - abstractarrowentity.getY();
            double d2 = target.getZ() - this.getZ();
            double d3 = Mth.sqrt((float) (d0 * d0 + d2 * d2));
            abstractarrowentity.shoot(d0, d1 + d3 * (double) 0.2F, d2, 1.6F, 0.0F);
            this.playSound(SoundEvents.ARROW_SHOOT, 1.0F, 1.0F / (this.getRandom().nextFloat() * 0.4F + 0.8F));
            this.level().addFreshEntity(abstractarrowentity);
            this.damageGuardItem(1, EquipmentSlot.MAINHAND, hand);
        }
        // if (ModList.get().isLoaded("musketmod")) ModCompat.shootGun(this);
    }

    @Override
    public void performCrossbowAttack(LivingEntity p_32337_, float p_32338_) {
        InteractionHand interactionhand = ProjectileUtil.getWeaponHoldingHand(p_32337_, item -> item instanceof CrossbowItem);
        ItemStack itemstack = p_32337_.getItemInHand(interactionhand);
        if (itemstack.getItem() instanceof CrossbowItem crossbowitem) {
            crossbowitem.performShooting(p_32337_.level(), p_32337_, interactionhand, itemstack, p_32338_, 0.0F, null);
        }

        this.onCrossbowAttackPerformed();
    }

    @Override
    public void setItemSlot(EquipmentSlot slotIn, ItemStack stack) {
        super.setItemSlot(slotIn, stack);
        switch (slotIn) {
            case CHEST:
                this.guardInventory.setItem(1, this.equipment.get(slotIn));
                break;
            case FEET:
                this.guardInventory.setItem(3, this.equipment.get(slotIn));
                break;
            case HEAD:
                this.guardInventory.setItem(0, this.equipment.get(slotIn));
                break;
            case LEGS:
                this.guardInventory.setItem(2, this.equipment.get(slotIn));
                break;
            case MAINHAND:
                this.guardInventory.setItem(5, this.equipment.get(slotIn));
                break;
            case OFFHAND:
                this.guardInventory.setItem(4, this.equipment.get(slotIn));
                break;
        }
    }

    @Override
    public ItemStack getProjectile(ItemStack shootable) {
        if (shootable.getItem() instanceof ProjectileWeaponItem) {
            Predicate<ItemStack> predicate = ((ProjectileWeaponItem) shootable.getItem()).getSupportedHeldProjectiles();
            ItemStack itemstack = ProjectileWeaponItem.getHeldProjectile(this, predicate);
            return itemstack.isEmpty() ? new ItemStack(Items.ARROW) : itemstack;
        } else {
            return ItemStack.EMPTY;
        }
    }

    public int getKickTicks() {
        return this.kickTicks;
    }

    public boolean isFollowing() {
        return this.entityData.get(FOLLOWING);
    }

    public void setFollowing(boolean following) {
        this.entityData.set(FOLLOWING, following);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return (!GuardConfig.COMMON.MobBlackList.get().contains(target.getEncodeId()) && !target.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && !this.isOwner(target) && super.canAttack(target));
    }

    @Override
    public void rideTick() {
        super.rideTick();
        if (this.getControlledVehicle() instanceof PathfinderMob creatureentity) {
            this.yBodyRot = creatureentity.yBodyRot;
        }
    }

    @Override
    public void onCrossbowAttackPerformed() {
        this.noActionTime = 0;
    }

    @Override
    public long getPersistentAngerEndTime() {
        return this.entityData.get(DATA_ANGER_END_TIME);
    }

    @Override
    public void setPersistentAngerEndTime(long persistentAngerEndTime) {
        this.entityData.set(DATA_ANGER_END_TIME, persistentAngerEndTime);
    }

    @Override
    public @org.jspecify.annotations.Nullable EntityReference<LivingEntity> getPersistentAngerTarget() {
        return persistentAngerTarget;
    }

    @Override
    public void setPersistentAngerTarget(@org.jspecify.annotations.Nullable EntityReference<LivingEntity> persistentAngerTarget) {
        this.persistentAngerTarget = persistentAngerTarget;
    }

    @Override
    public void startPersistentAngerTimer() {
        this.setTimeToRemainAngry(PERSISTENT_ANGER_TIME.sample(this.random));
    }

    @Override
    public void setTarget(LivingEntity entity) {
        if (entity != null && entity.isAlive() && (((this.getTeam() != null && entity.getTeam() != null && this.getTeam().isAlliedTo(entity.getTeam()))) || GuardConfig.COMMON.MobBlackList.get().contains(EntityType.getKey(entity.getType()).toString()) || entity.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) || this.isOwner(entity) || (entity instanceof TamableAnimal tamed && (tamed.getOwner() != null && tamed.getOwner().getUUID().equals(this.getOwnerId())))))
            return;
        super.setTarget(entity);
    }

    public void gossip(Villager villager, long gameTime) {
        if (gameTime < this.lastGossipTime || gameTime >= this.lastGossipTime + 1200L) {
            this.gossips.transferFrom(villager.getGossips(), this.random, 10);
            this.lastGossipTime = gameTime;
        }
    }

    @Override
    protected void blockedByItem(LivingEntity defender, DamageSource source, float damage, boolean fullyBlocked) {
        if (this.isKicking()) {
            this.setKicking(false);
        }
        super.blockedByItem(defender, source, damage, fullyBlocked);
    }


    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        boolean configValues = player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && GuardConfig.COMMON.giveGuardStuffHOTV.get() || player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && GuardConfig.COMMON.setGuardPatrolHotv.get() || player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && GuardConfig.COMMON.giveGuardStuffHOTV.get() && GuardConfig.COMMON.setGuardPatrolHotv.get() || this.getPlayerReputation(player) >= GuardConfig.COMMON.reputationRequirement.get() || player.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && !GuardConfig.COMMON.giveGuardStuffHOTV.get() && !GuardConfig.COMMON.setGuardPatrolHotv.get() || this.getOwnerId() != null && this.getOwnerId().equals(player.getUUID());
        boolean inventoryRequirements = !player.isSecondaryUseActive();
        if (inventoryRequirements) {
            if (this.getTarget() != player && this.isEffectiveAi() && configValues) {
                if (player instanceof ServerPlayer) {
                    player.swing(hand, SwingAnimation.DEFAULT, true);
                    this.openGui((ServerPlayer) player);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.CONSUME;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public void onReputationEventFrom(ReputationEventType reputationEventType, Entity entity) {
    }


    @Override
    protected void hurtArmor(DamageSource damageSource, float damage) {
        if (this.random.nextFloat() < GuardConfig.COMMON.chanceToBreakEquipment.get().floatValue())
            this.doHurtEquipment(damageSource, damage, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
    }

    @Override
    public void thunderHit(ServerLevel p_241841_1_, LightningBolt p_241841_2_) {
        if (p_241841_1_.getDifficulty() != Difficulty.PEACEFUL && EventHooks.canLivingConvert(this, EntityTypes.WITCH, (timer) -> {
        })) {
            Witch witchentity = EntityTypes.WITCH.create(p_241841_1_, EntitySpawnReason.EVENT);
            if (witchentity == null) return;
            witchentity.copyPosition(this);
            witchentity.finalizeSpawn(p_241841_1_, p_241841_1_.getCurrentDifficultyAt(witchentity.blockPosition()), EntitySpawnReason.CONVERSION, null);
            witchentity.setNoAi(this.isNoAi());
            witchentity.setCustomName(this.getCustomName());
            witchentity.setCustomNameVisible(this.isCustomNameVisible());
            witchentity.setPersistenceRequired();
            p_241841_1_.addFreshEntityWithPassengers(witchentity);
            this.discard();
        } else {
            super.thunderHit(p_241841_1_, p_241841_2_);
        }
    }

    public void openGui(ServerPlayer player) {
        this.setOwnerId(player.getUUID());
        if (player.containerMenu != player.inventoryMenu) {
            player.closeContainer();
        }
        this.interacting = true;
        player.nextContainerCounter();
        PacketDistributor.sendToPlayer(player, new GuardOpenInventoryPacket(player.containerCounter, this.guardInventory.getContainerSize(), this.getId()));
        player.containerMenu = new GuardContainer(player.containerCounter, player.getInventory(), this.guardInventory, this);
        player.initMenu(player.containerMenu);
        NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, player.containerMenu));
    }


    public boolean isEating() {
        return isConsumable(this.getUseItem()) && this.isUsingItem();
    }

    public boolean isPatrolling() {
        return this.entityData.get(PATROLLING);
    }

    public void setPatrolling(boolean patrolling) {
        this.entityData.set(PATROLLING, patrolling);
    }

    //@Override
    public boolean canFireProjectileWeapon(ProjectileWeaponItem item) {
        return item instanceof BowItem || item instanceof CrossbowItem;
    }

    public static boolean isConsumable(ItemStack stack) {
        return stack.getUseAnimation() == ItemUseAnimation.EAT || stack.getUseAnimation() == ItemUseAnimation.DRINK && !(stack.getItem() instanceof SplashPotionItem);
    }

    public void tryToTeleportToOwner() {
        LivingEntity livingentity = this.getOwner();
        if (livingentity != null) {
            this.teleportToAroundBlockPos(livingentity.blockPosition());
        }
    }

    public boolean shouldTryTeleportToOwner() {
        LivingEntity livingentity = this.getOwner();
        return livingentity != null && this.distanceToSqr(this.getOwner()) >= 144.0 && GuardConfig.COMMON.guardTeleport.get() && this.getTarget() == null;
    }

    private void teleportToAroundBlockPos(BlockPos pos) {
        for (int i = 0; i < 10; i++) {
            int j = this.random.nextIntBetweenInclusive(-4, 4);
            int k = this.random.nextIntBetweenInclusive(-4, 4);
            if (Math.abs(j) >= 3 || Math.abs(k) >= 3) {
                int l = this.random.nextIntBetweenInclusive(-1, 1);
                if (this.maybeTeleportTo(pos.getX() + j, pos.getY() + l, pos.getZ() + k)) {
                    return;
                }
            }
        }
    }

    private boolean maybeTeleportTo(int x, int y, int z) {
        if (!this.canTeleportTo(new BlockPos(x, y, z))) {
            return false;
        } else {
            this.snapTo((double) x + 0.5, y, (double) z + 0.5, this.getYRot(), this.getXRot());
            this.navigation.stop();
            return true;
        }
    }

    private boolean canTeleportTo(BlockPos pos) {
        PathType pathtype = WalkNodeEvaluator.getPathTypeStatic(this, pos);
        if (pathtype != PathType.WALKABLE) {
            return false;
        } else {
            BlockState blockstate = this.level().getBlockState(pos.below());
            if (blockstate.getBlock() instanceof LeavesBlock) {
                return false;
            } else {
                BlockPos blockpos = pos.subtract(this.blockPosition());
                return this.level().noCollision(this, this.getBoundingBox().move(blockpos));
            }
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (this.isInWater() && this.isVisuallySwimming()) {
            double d0 = this.getLookAngle().y;
            double d1 = d0 < -0.2 ? 0.085 : 0.06;
            this.moveRelative(0.05F, input);
            if (d0 <= 0.0 || this.jumping || !this.level().getBlockState(BlockPos.containing(this.getX(), this.getY() + 1.0 - 0.1, this.getZ())).getFluidState().isEmpty()) {
                Vec3 vec3 = this.getDeltaMovement();
                this.setDeltaMovement(vec3.add(0.0, (d0 - vec3.y) * d1, 0.0));
            }
        }
        super.travel(input);
    }
    public static List<ItemStack> getItemsFromLootTable(LivingEntity entity) {
        LootTable loot = entity.level().getServer().reloadableRegistries().getLootTable(getLootTableFromData());
        LootParams.Builder lootcontext$builder = (new LootParams.Builder((ServerLevel) entity.level()).withParameter(LootContextParams.THIS_ENTITY, entity));
        return loot.getRandomItems(lootcontext$builder.create(GuardLootTables.SLOT));
    }

    public static ResourceKey<LootTable> getLootTableFromData() {
        Identifier lootTable = Identifier.fromNamespaceAndPath(GuardVillagers.MODID, "entities/guard_armor");
        return ResourceKey.create(Registries.LOOT_TABLE, lootTable);
    }

    public void setVariant(String variant) {
        this.entityData.set(GUARD_VARIANT, variant);
    }

    public String getVariant() {
        String variant = this.entityData.get(GUARD_VARIANT);
        return !variant.isEmpty() ? variant : "plains";
    }

    public void damageGuardItem(int damage, EquipmentSlot slotToDamage, ItemStack item) {
        if (this.random.nextFloat() < GuardConfig.COMMON.chanceToBreakEquipment.get().floatValue()) {
            item.hurtAndBreak(damage, this, slotToDamage);
        }
    }

    public static class DefendVillageGuardGoal extends TargetGoal {
        private final Guard guard;
        private LivingEntity villageAggressorTarget;

        public DefendVillageGuardGoal(Guard guardIn) {
            super(guardIn, true, true);
            this.guard = guardIn;
            this.setFlags(EnumSet.of(Flag.TARGET, Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            AABB axisalignedbb = this.guard.getBoundingBox().inflate(10.0D, 8.0D, 10.0D);
            List<Villager> list = guard.level().getEntitiesOfClass(Villager.class, axisalignedbb);
            List<Player> list1 = guard.level().getEntitiesOfClass(Player.class, axisalignedbb);
            for (Villager villager : list) {
                for (Player player : list1) {
                    int i = villager.getPlayerReputation(player);
                    if (i <= GuardConfig.COMMON.reputationRequirementToBeAttacked.get()) {
                        this.villageAggressorTarget = player;
                        if (villageAggressorTarget.getTeam() != null && guard.getTeam() != null && guard.getTeam().isAlliedTo(villageAggressorTarget.getTeam()))
                            return false;
                    }
                }
            }
            return villageAggressorTarget != null && !villageAggressorTarget.hasEffect(MobEffects.HERO_OF_THE_VILLAGE) && !this.villageAggressorTarget.isSpectator() && !((Player) this.villageAggressorTarget).isCreative();
        }

        @Override
        public void start() {
            this.guard.setTarget(this.villageAggressorTarget);
            super.start();
        }
    }

    public static class FollowHeroGoal extends Goal {
        private final Guard guard;
        private LivingEntity owner;
        private final double speedModifier;
        private final PathNavigation navigation;
        private int timeToRecalcPath;
        private final float stopDistance;
        private final float startDistance;
        private float oldWaterCost;

        public FollowHeroGoal(Guard guard, double speedModifier, float startDistance, float stopDistance) {
            this.guard = guard;
            this.speedModifier = speedModifier;
            this.navigation = guard.getNavigation();
            this.startDistance = startDistance;
            this.stopDistance = stopDistance;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity livingentity = this.guard.getOwner();
            if (livingentity == null) {
                return false;
            } else if (this.guard.distanceToSqr(livingentity) < (double) (this.startDistance * this.startDistance)) {
                return false;
            } else {
                this.owner = livingentity;
                return this.guard.isFollowing();
            }
        }

        @Override
        public boolean canContinueToUse() {
            if (!this.navigation.isDone()) {
                return this.guard.distanceToSqr(this.owner) >= (double) (this.stopDistance * this.stopDistance) && this.guard.isFollowing();
            } else {
                return false;
            }
        }

        @Override
        public void start() {
            this.timeToRecalcPath = 0;
            this.oldWaterCost = this.guard.getPathfindingMalus(PathType.WATER);
            this.guard.setPathfindingMalus(PathType.WATER, 0.0F);
        }

        @Override
        public void stop() {
            this.owner = null;
            this.navigation.stop();
            this.guard.setPathfindingMalus(PathType.WATER, this.oldWaterCost);
        }

        @Override
        public void tick() {
            boolean shouldTryTeleportToOwner = this.guard.shouldTryTeleportToOwner();
            if (!shouldTryTeleportToOwner) {
                this.guard.getLookControl().setLookAt(this.owner, 10.0F, (float) this.guard.getMaxHeadXRot());
            }

            if (--this.timeToRecalcPath <= 0) {
                this.timeToRecalcPath = this.adjustedTickDelay(10);
                if (shouldTryTeleportToOwner) {
                    this.guard.tryToTeleportToOwner();
                } else {
                    this.navigation.moveTo(this.owner, this.speedModifier);
                }
            }
        }
    }

    public static class GuardMeleeGoal extends MeleeAttackGoal {
        private static final double DEFAULT_ATTACK_REACH = Math.sqrt(2.04F) - (double) 0.6F;
        public final Guard guard;

        @Override
        public void start() {
            super.start();
            this.guard.setAggressive(true);
        }

        @Override
        public void stop() {
            super.stop();
            this.guard.setAggressive(false);
        }

        public GuardMeleeGoal(Guard guard, double speedIn, boolean useLongMemory) {
            super(guard, speedIn, useLongMemory);
            this.guard = guard;
        }

        @Override
        public boolean canUse() {
            return !(mob.getMainHandItem().getItem() instanceof CrossbowItem) && !(mob.getMainHandItem().getItem() instanceof BowItem) && this.guard.getTarget() != null && !this.guard.isEating() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && this.guard.getTarget() != null;
        }

        @Override
        public void tick() {
            LivingEntity target = guard.getTarget();
            if (target != null) {
                if (target.distanceTo(guard) <= 3.0D) {
                    guard.getMoveControl().strafe(-2.0F, 0.0F);
                    guard.lookAt(target, 30.0F, 30.0F);
                }
                if (path != null && target.distanceTo(guard) <= 2.5D) guard.getNavigation().stop();
                super.tick();
            }
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity enemy) {
            if (canPerformAttack(enemy)) {
                this.resetAttackCooldown();
                this.guard.stopUsingItem();
                if (guard.shieldCoolDown == 0) this.guard.shieldCoolDown = 8;
                this.guard.swingForAttack(InteractionHand.MAIN_HAND);
                if (this.guard.level() instanceof ServerLevel serverLevel) {
                    this.guard.doHurtTarget(serverLevel, enemy);
                }
            }
        }

        @Override
        protected boolean canPerformAttack(LivingEntity mob) {
            return this.isTimeToAttack() && this.mobHitBox(this.mob).inflate(0.65).intersects(this.mobHitBox(mob)) && this.mob.getSensing().hasLineOfSight(mob);
        }

        protected AABB mobHitBox(LivingEntity mob) {
            Entity entity = mob.getVehicle();
            AABB aabb;
            if (entity != null) {
                AABB aabb1 = entity.getBoundingBox();
                AABB aabb2 = mob.getBoundingBox();
                aabb = new AABB(Math.min(aabb2.minX, aabb1.minX), aabb2.minY, Math.min(aabb2.minZ, aabb1.minZ), Math.max(aabb2.maxX, aabb1.maxX), aabb2.maxY, Math.max(aabb2.maxZ, aabb1.maxZ));
            } else {
                aabb = mob.getBoundingBox();
            }

            return aabb.inflate(DEFAULT_ATTACK_REACH, 0.0D, DEFAULT_ATTACK_REACH);
        }
    }

    public static class GuardBowAttack extends RangedBowAttackGoal<Guard> {
        protected Guard guard;

        public GuardBowAttack(Guard mob, double speedModifier, int attackIntervalMin, float attackRadius) {
            super(mob, speedModifier, attackIntervalMin, attackRadius);
            this.guard = mob;
        }

        @Override
        public boolean canUse() {
            return guard.getTarget() != null && this.isBowInMainhand() && !guard.isEating() && !guard.isBlocking();
        }

        protected boolean isBowInMainhand() {
            return guard.getMainHandItem().getItem() instanceof BowItem;
        }

        @Override
        public void tick() {
            super.tick();
            LivingEntity attacker = guard.getTarget();
            if (attacker != null && attacker.isAlive()) {
                this.guard.getLookControl().setLookAt(attacker);
                this.guard.lookAt(attacker, 30.0F, 30.0F);
            }
            if (guard.isPatrolling()) {
                guard.getNavigation().stop();
                guard.getMoveControl().strafe(0.0F, 0.0F);
            }
            if (RangedCrossbowAttackPassiveGoal.friendlyInLineOfSight(guard)) {
                this.guard.stopUsingItem();
            }
        }

        @Override
        public boolean canContinueToUse() {
            return (this.canUse()) && this.isBowInMainhand() && guard.getTarget() != null && guard.getTarget().isAlive();
        }

        @Override
        public void stop() {
            super.stop();
            this.guard.stopUsingItem();
        }

    }

    public static class GuardInteractDoorGoal extends OpenDoorGoal {
        private final Guard guard;

        public GuardInteractDoorGoal(Guard pMob, boolean pCloseDoor) {
            super(pMob, pCloseDoor);
            this.guard = pMob;
        }

        @Override
        public boolean canUse() {
            return super.canUse();
        }

        @Override
        public void start() {
            if (areOtherMobsComingThroughDoor(guard)) {
                super.start();
                guard.swingForAttack(InteractionHand.MAIN_HAND);
            }
        }

        private boolean areOtherMobsComingThroughDoor(Guard pEntity) {
            List<? extends PathfinderMob> nearbyEntityList = pEntity.level().getEntitiesOfClass(PathfinderMob.class, pEntity.getBoundingBox().inflate(4.0D));
            if (!nearbyEntityList.isEmpty()) {
                for (PathfinderMob mob : nearbyEntityList) {
                    if (mob.blockPosition().closerToCenterThan(pEntity.position(), 2.0D))
                        return isMobComingThroughDoor(mob);
                }
            }
            return false;
        }

        private boolean isMobComingThroughDoor(PathfinderMob pEntity) {
            if (pEntity.getNavigation() == null) {
                return false;
            } else {
                Path path = pEntity.getNavigation().getPath();
                if (path == null || path.isDone()) {
                    return false;
                } else {
                    Node node = path.getPreviousNode();
                    if (node == null) {
                        return false;
                    } else {
                        Node node1 = path.getNextNode();
                        return pEntity.blockPosition().equals(node.asBlockPos()) || pEntity.blockPosition().equals(node1.asBlockPos());
                    }
                }
            }
        }
    }

    public static class GuardLookAtAndStopMovingWhenBeingTheInteractionTarget extends Goal {
        private final Guard guard;
        private Villager villager;

        public GuardLookAtAndStopMovingWhenBeingTheInteractionTarget(Guard guard) {
            this.guard = guard;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            List<Villager> list = this.guard.level().getEntitiesOfClass(Villager.class, guard.getBoundingBox().inflate(10.0D));
            if (!list.isEmpty()) {
                for (Villager villager : list) {
                    if (villager.getBrain().hasMemoryValue(MemoryModuleType.INTERACTION_TARGET) && villager.getBrain().getMemory(MemoryModuleType.INTERACTION_TARGET).get() == guard) {
                        this.villager = villager;
                        return true;
                    }
                }
            }
            return false;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            super.tick();
            guard.getNavigation().stop();
            guard.lookAt(villager, 30.0F, 30.0F);
            guard.getLookControl().setLookAt(villager);
        }
    }

    public static class GuardEatFoodGoal extends Goal {
        public final Guard guard;

        public GuardEatFoodGoal(Guard guard) {
            this.guard = guard;
        }

        @Override
        public boolean canUse() {
            return guard.getHealth() < guard.getMaxHealth() && isConsumable(guard.getOffhandItem()) && guard.isEating() || guard.getHealth() < guard.getMaxHealth() && isConsumable(guard.getOffhandItem()) && guard.getTarget() == null && !guard.isAggressive();
        }

        @Override
        public boolean canContinueToUse() {
            List<LivingEntity> list = this.guard.level().getEntitiesOfClass(LivingEntity.class, this.guard.getBoundingBox().inflate(5.0D, 3.0D, 5.0D));
            if (!list.isEmpty()) {
                for (LivingEntity mob : list) {
                    if (mob != null) {
                        if (mob instanceof Mob && ((Mob) mob).getTarget() instanceof Guard) {
                            return false;
                        }
                    }
                }
            }
            return guard.isUsingItem() && guard.getTarget() == null && guard.getHealth() < guard.getMaxHealth() || guard.getTarget() != null && guard.getHealth() < guard.getMaxHealth() / 2 + 2 && guard.isEating();
            // Guards will only keep eating until they're up to full health if they're not aggroed, otherwise they will just heal back above half health and then join back the fight.
        }

        @Override
        public void start() {
            guard.startUsingItem(InteractionHand.OFF_HAND);
        }
    }

    public static class GuardRunToEatGoal extends RandomStrollGoal {
        private final Guard guard;
        private int walkTimer;

        public GuardRunToEatGoal(Guard guard) {
            super(guard, 1.0D);
            this.guard = guard;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.TARGET, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return guard.getHealth() < (guard.getMaxHealth() / 2) && isConsumable(guard.getOffhandItem()) && !guard.isEating() && guard.getTarget() != null && this.getPosition() != null;
        }

        @Override
        public void start() {
            super.start();
            this.guard.setTarget(null);
            if (this.walkTimer <= 0) {
                this.walkTimer = 20;
            }
        }

        @Override
        public void tick() {
            --walkTimer;
            List<LivingEntity> list = this.guard.level().getEntitiesOfClass(LivingEntity.class, this.guard.getBoundingBox().inflate(5.0D, 3.0D, 5.0D));
            if (!list.isEmpty()) {
                for (LivingEntity mob : list) {
                    if (mob != null) {
                        if (mob.getLastHurtMob() instanceof Guard || mob instanceof Mob && ((Mob) mob).getTarget() instanceof Guard) {
                            if (walkTimer < 20) this.walkTimer += 5;
                        }
                    }
                }
            }
        }

        @Override
        protected Vec3 getPosition() {
            List<LivingEntity> list = this.guard.level().getEntitiesOfClass(LivingEntity.class, this.guard.getBoundingBox().inflate(5.0D, 3.0D, 5.0D));
            if (!list.isEmpty()) {
                for (LivingEntity mob : list) {
                    if (mob != null) {
                        if (mob.getLastHurtMob() instanceof Guard || mob instanceof Mob && ((Mob) mob).getTarget() instanceof Guard) {
                            return DefaultRandomPos.getPosAway(guard, 16, 7, mob.position());
                        }
                    }
                }
            }
            return super.getPosition();
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() && this.walkTimer > 0 && !guard.isEating();
        }

        @Override
        public void stop() {
            super.stop();
            this.guard.startUsingItem(InteractionHand.OFF_HAND);
            this.guard.getNavigation().stop();
        }
    }

    public static class FollowShieldGuards extends Goal {
        private static final TargetingConditions NEARBY_GUARDS = TargetingConditions.forNonCombat().range(8.0D).ignoreLineOfSight();
        private final Guard taskOwner;
        private Guard guardtofollow;
        private double x;
        private double y;
        private double z;

        public FollowShieldGuards(Guard taskOwnerIn) {
            this.taskOwner = taskOwnerIn;
        }

        @Override
        public boolean canUse() {
            List<? extends Guard> list = this.taskOwner.level().getEntitiesOfClass(this.taskOwner.getClass(), this.taskOwner.getBoundingBox().inflate(8.0D, 8.0D, 8.0D));
            if (!list.isEmpty()) {
                for (Guard guard : list) {
                    //if (!guard.isInvisible() && guard.getOffhandItem().canPerformAction(ItemAbilities.SHIELD_BLOCK) && guard.isBlocking() && this.taskOwner.level().getEntitiesOfClass(Guard.class, this.taskOwner.getBoundingBox().inflate(5.0D), g -> g != guard && !g.isRemoved()).size() < 5) {
                    if (!guard.isInvisible() && isActivelyBlocking(guard) && guard.isBlocking() && this.taskOwner.level().getEntitiesOfClass(Guard.class, this.taskOwner.getBoundingBox().inflate(5.0D), g -> g != guard && !g.isRemoved()).size() < 5) {
                        if (!(taskOwner.getMainHandItem().getItem() instanceof ProjectileWeaponItem)) {
                            this.guardtofollow = guard;
                            Vec3 vec3d = this.getPosition();
                            if (vec3d == null) {
                                return false;
                            } else {
                                this.x = vec3d.x;
                                this.y = vec3d.y;
                                this.z = vec3d.z;
                                return true;
                            }
                        }
                    }
                }
            }
            return false;
        }

        @Nullable
        protected Vec3 getPosition() {
            return DefaultRandomPos.getPosTowards(this.taskOwner, 16, 7, this.guardtofollow.position(), (float) Math.PI / 2F);
        }

        @Override
        public boolean canContinueToUse() {
            return !this.taskOwner.getNavigation().isDone() && !this.taskOwner.isVehicle();
        }

        @Override
        public void stop() {
            this.taskOwner.getNavigation().stop();
            super.stop();
        }

        @Override
        public void start() {
            this.taskOwner.getNavigation().moveTo(x, y, z, 0.4D);
        }
    }

    public static class RangedCrossbowAttackPassiveGoal<T extends Guard> extends Goal {
        public static final UniformInt PATHFINDING_DELAY_RANGE = TimeUtil.rangeOfSeconds(1, 2);
        private final T mob;
        private final double speedModifier;
        private final float attackRadiusSqr;
        protected double wantedX;
        protected double wantedY;
        protected double wantedZ;
        private CrossbowState crossbowState = CrossbowState.UNCHARGED;
        private int seeTime;
        private int attackDelay;
        private int updatePathDelay;

        public RangedCrossbowAttackPassiveGoal(T pMob, double pSpeedModifier, float pAttackRadius) {
            this.mob = pMob;
            this.speedModifier = pSpeedModifier;
            this.attackRadiusSqr = pAttackRadius * pAttackRadius;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return this.isValidTarget() && this.isHoldingCrossbow();
        }

        private boolean isHoldingCrossbow() {
            return this.mob.isHolding(is -> is.getItem() instanceof CrossbowItem);
        }

        @Override
        public boolean canContinueToUse() {
            return this.isValidTarget() && (this.canUse() || !this.mob.getNavigation().isDone()) && this.isHoldingCrossbow();
        }

        private boolean isValidTarget() {
            return this.mob.getTarget() != null && this.mob.getTarget().isAlive();
        }

        @Override
        public void stop() {
            super.stop();
            this.mob.setAggressive(false);
            this.mob.setTarget(null);
            this.seeTime = 0;
            if (this.mob.isUsingItem()) {
                this.mob.stopUsingItem();
                this.mob.setChargingCrossbow(false);
            }
            this.mob.setPose(Pose.STANDING);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void start() {
            this.mob.setAggressive(true);
        }

        @Override
        public void tick() {
            this.mob.setAggressive(true);
            LivingEntity livingentity = this.mob.getTarget();
            if (livingentity != null) {
                boolean canSee = this.mob.getSensing().hasLineOfSight(livingentity);
                boolean hasSeenEntityRecently = this.seeTime > 0;
                if (canSee != hasSeenEntityRecently) {
                    this.seeTime = 0;
                }
                if (canSee) {
                    ++this.seeTime;
                } else {
                    --this.seeTime;
                }
                double d0 = this.mob.distanceToSqr(livingentity);
                double d1 = livingentity.distanceTo(this.mob);
                if (d1 <= 4.0D && !this.mob.isPatrolling()) {
                    this.mob.getMoveControl().strafe(this.mob.isUsingItem() ? -0.5F : -3.0F, 0.0F);
                    this.mob.lookAt(livingentity, 30.0F, 30.0F);
                }
                boolean canSee2 = (d0 > (double) this.attackRadiusSqr || this.seeTime < 5) && this.attackDelay == 0;
                if (canSee2) {
                    --this.updatePathDelay;
                    if (this.updatePathDelay <= 0 && !this.mob.isPatrolling()) {
                        this.mob.getNavigation().moveTo(livingentity, this.canRun() ? this.speedModifier : this.speedModifier * 0.5D);
                        this.updatePathDelay = PATHFINDING_DELAY_RANGE.sample(this.mob.getRandom());
                    }
                } else {
                    this.updatePathDelay = 0;
                    this.mob.getNavigation().stop();
                }
                this.mob.lookAt(livingentity, 30.0F, 30.0F);
                this.mob.getLookControl().setLookAt(livingentity, 30.0F, 30.0F);
                if (this.crossbowState == CrossbowState.FIND_NEW_POSITION) {
                    this.mob.stopUsingItem();
                    this.mob.setChargingCrossbow(false);
                    if (this.findPosition())
                        this.mob.getNavigation().moveTo(this.wantedX, this.wantedY, this.wantedZ, this.mob.isCrouching() ? 0.5D : 0.9D);
                    this.crossbowState = CrossbowState.UNCHARGED;
                } else if (this.crossbowState == CrossbowState.UNCHARGED) {
                    if (!canSee2 && !this.mob.isPatrolling() || this.mob.isPatrolling() && canSee && !friendlyInLineOfSight(this.mob)) {
                        this.mob.startUsingItem(ProjectileUtil.getWeaponHoldingHand(this.mob, item -> item instanceof CrossbowItem));
                        this.crossbowState = CrossbowState.CHARGING;
                        this.mob.setChargingCrossbow(true);
                    }
                } else if (this.crossbowState == CrossbowState.CHARGING) {
                    if (!this.mob.isUsingItem()) {
                        this.crossbowState = CrossbowState.UNCHARGED;
                    }
                    int i = this.mob.getTicksUsingItem();
                    ItemStack itemstack = this.mob.getUseItem();
                    if (i >= CrossbowItem.getChargeDuration(itemstack, this.mob) || CrossbowItem.isCharged(itemstack)) {
                        this.mob.releaseUsingItem();
                        this.crossbowState = CrossbowState.CHARGED;
                        this.attackDelay = 10;
                        this.mob.setChargingCrossbow(false);
                    }
                } else if (this.crossbowState == CrossbowState.CHARGED) {
                    --this.attackDelay;
                    if (this.attackDelay == 0) {
                        this.crossbowState = CrossbowState.READY_TO_ATTACK;
                    }
                } else if (this.crossbowState == CrossbowState.READY_TO_ATTACK && canSee) {
                    if (friendlyInLineOfSight(this.mob) && !this.mob.isPatrolling())
                        this.crossbowState = CrossbowState.FIND_NEW_POSITION;
                    else {
                        this.mob.performRangedAttack(livingentity, 1.0F);
                        this.crossbowState = CrossbowState.UNCHARGED;
                    }
                }
            }

        }

        public static boolean friendlyInLineOfSight(Mob mob) {
            Vec3 lookAngle = mob.getViewVector(1.0F);
            AABB aabb = mob.getBoundingBox().expandTowards(lookAngle.scale(6.0D)).inflate(1.0, 1.0, 1.0);
            List<Entity> list = mob.level().getEntities(mob, aabb);
            for (Entity guard : list) {
                if (guard != mob.getTarget()) {
                    boolean isVillager = ((Guard) mob).getOwner() == guard || guard.getType() == EntityTypes.VILLAGER || guard.getType() == GuardEntityType.GUARD.get() || guard.getType() == EntityTypes.IRON_GOLEM;
                    if (isVillager) {
                        Vec3 vector3d = mob.getLookAngle();
                        Vec3 vector3d1 = guard.position().vectorTo(mob.position()).normalize();
                        vector3d1 = new Vec3(vector3d1.x, vector3d1.y, vector3d1.z);
                        if (vector3d1.dot(vector3d) < GuardConfig.COMMON.friendlyFireCheckValue.get().doubleValue() && mob.hasLineOfSight(guard))
                            return GuardConfig.COMMON.FriendlyFire.get();
                    }
                }
            }
            return false;
        }

        public boolean findPosition() {
            Vec3 vector3d = this.getPosition();
            if (vector3d == null) {
                return false;
            } else {
                this.wantedX = vector3d.x;
                this.wantedY = vector3d.y;
                this.wantedZ = vector3d.z;
                return true;
            }
        }

        @Nullable
        protected Vec3 getPosition() {
            return DefaultRandomPos.getPos(this.mob, 16, 7);
        }

        private boolean canRun() {
            return this.crossbowState == CrossbowState.UNCHARGED;
        }

        public enum CrossbowState {
            UNCHARGED, CHARGING, CHARGED, READY_TO_ATTACK, FIND_NEW_POSITION
        }
    }

    public static class KickGoal extends Goal {
        public final Guard guard;

        public KickGoal(Guard guard) {
            this.guard = guard;
        }

        @Override
        public boolean canUse() {
            return guard.getTarget() != null && guard.getTarget().distanceTo(guard) <= 2.5D && guard.getMainHandItem().getItem().useOnRelease(guard.getMainHandItem()) && !guard.isBlocking() && guard.kickCoolDown == 0;
        }

        @Override
        public void start() {
            guard.setKicking(true);
            if (guard.kickTicks <= 0) {
                guard.kickTicks = 10;
            }
            if (guard.level() instanceof net.minecraft.server.level.ServerLevel serverLevel && guard.getTarget() != null) {
                guard.doHurtTarget(serverLevel, guard.getTarget());
            }
        }

        @Override
        public void stop() {
            guard.setKicking(false);
            guard.kickCoolDown = 50;
        }
    }

    public static class RaiseShieldGoal extends Goal {
        public final Guard guard;

        public RaiseShieldGoal(Guard guard) {
            this.guard = guard;
        }

        @Override
        public boolean canUse() {
            ItemStack off = guard.getOffhandItem();
            boolean hasBlockItem = !off.isEmpty() && off.has(DataComponents.BLOCKS_ATTACKS);
            return !CrossbowItem.isCharged(guard.getMainHandItem()) && (hasBlockItem && raiseShield() && guard.shieldCoolDown == 0 && !guard.getOffhandItem().getItem().equals(BuiltInRegistries.ITEM.get(Identifier.fromNamespaceAndPath("piglinproliferation", "buckler"))));
        }

        @Override
        public boolean canContinueToUse() {
            return this.canUse();
        }

        @Override
        public void start() {
            ItemStack off = guard.getOffhandItem();
            if (!off.isEmpty() && off.has(DataComponents.BLOCKS_ATTACKS))
                guard.startUsingItem(InteractionHand.OFF_HAND);
        }

        @Override
        public void stop() {
            if (!GuardConfig.COMMON.GuardRaiseShield.get()) guard.stopUsingItem();
        }

        protected boolean raiseShield() {
            LivingEntity target = guard.getTarget();
            if (target != null && guard.shieldCoolDown == 0) {
                boolean ranged = guard.getMainHandItem().getItem() instanceof CrossbowItem || guard.getMainHandItem().getItem() instanceof BowItem;
                return guard.distanceTo(target) <= 4.0D || target instanceof Creeper || target instanceof RangedAttackMob && target.distanceTo(guard) >= 5.0D && !ranged || target instanceof Ravager || GuardConfig.COMMON.GuardRaiseShield.get();
            }
            return false;
        }
    }

    public static class HeroHurtByTargetGoal extends TargetGoal {
        private final Guard guard;
        private LivingEntity attacker;
        private int timestamp;

        public HeroHurtByTargetGoal(Guard guard) {
            super(guard, false);
            this.guard = guard;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            LivingEntity livingentity = this.guard.getOwner();
            if (livingentity == null) {
                return false;
            } else {
                this.attacker = livingentity.getLastHurtByMob();
                int i = livingentity.getLastHurtByMobTimestamp();
                return i != this.timestamp && this.canAttack(this.attacker, TargetingConditions.DEFAULT);
            }
        }

        @Override
        protected boolean canAttack(@Nullable LivingEntity potentialTarget, TargetingConditions targetPredicate) {
            return super.canAttack(potentialTarget, targetPredicate) && !(potentialTarget instanceof IronGolem) && !(potentialTarget instanceof Guard);
        }

        @Override
        public void start() {
            this.mob.setTarget(this.attacker);
            LivingEntity livingentity = this.guard.getOwner();
            if (livingentity != null) {
                this.timestamp = livingentity.getLastHurtByMobTimestamp();
            }
            super.start();
        }
    }

    public static class HeroHurtTargetGoal extends TargetGoal {
        private final Guard guard;
        private LivingEntity attacker;
        private int timestamp;

        public HeroHurtTargetGoal(Guard theEntityTameableIn) {
            super(theEntityTameableIn, false);
            this.guard = theEntityTameableIn;
            this.setFlags(EnumSet.of(Goal.Flag.TARGET));
        }

        public boolean canUse() {
            LivingEntity livingentity = this.guard.getOwner();
            if (livingentity == null) {
                return false;
            } else {
                this.attacker = livingentity.getLastHurtMob();
                int i = livingentity.getLastHurtMobTimestamp();
                return i != this.timestamp && this.canAttack(this.attacker, TargetingConditions.DEFAULT);
            }
        }

        @Override
        protected boolean canAttack(@Nullable LivingEntity potentialTarget, TargetingConditions targetPredicate) {
            return super.canAttack(potentialTarget, targetPredicate) && !(potentialTarget instanceof AbstractVillager) && !(potentialTarget instanceof Guard);
        }

        @Override
        public void start() {
            this.mob.setTarget(this.attacker);
            LivingEntity livingentity = this.guard.getOwner();
            if (livingentity != null) {
                this.timestamp = livingentity.getLastHurtMobTimestamp();
            }
            super.start();
        }
    }

    public static class WalkBackToCheckPointGoal extends Goal {
        private final Guard guard;
        private final double speed;
        private long delayTime = 0L;
        private int ticksRan = 0;
        private boolean stop;

        public WalkBackToCheckPointGoal(Guard guard, double speedIn) {
            this.guard = guard;
            this.speed = speedIn;
        }

        @Override
        public boolean canUse() {
            return this.canPatrol() && this.guard.getNavigation().isDone();
        }

        public boolean canPatrol() {
            return guard.getTarget() == null && this.guard.getPatrolPos() != null && !this.guard.blockPosition().equals(this.guard.getPatrolPos()) && !guard.isFollowing() && guard.isPatrolling() && (guard.level().getGameTime() - delayTime) > 200L;
        }

        @Override
        public boolean canContinueToUse() {
            return this.canPatrol() && this.guard.getNavigation().isInProgress() && !stop;
        }

        @Override
        public void start() {
            if (ticksRan > 200) this.ticksRan = 0;
            this.stop = false;
            BlockPos blockpos = this.guard.getPatrolPos();
            if (blockpos != null && !this.guard.blockPosition().equals(this.guard.getPatrolPos()) && !this.guard.getNavigation().isInProgress()) {
                Path path = this.guard.getNavigation().createPath(blockpos, 0);
                this.guard.getNavigation().moveTo(path, this.speed);
            }
        }

        @Override
        public void tick() {
            if (this.guard.getNavigation().getPath() != null && !this.guard.getNavigation().getPath().canReach()) {
                this.ticksRan++;
                if (!this.guard.blockPosition().equals(this.guard.getPatrolPos()) && ticksRan > 200)
                    this.stop = true;
            }
        }

        @Override
        public void stop() {
            if (stop) this.delayTime = this.guard.level().getGameTime();
            this.guard.getNavigation().stop();
            this.stop = false;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    public static class SinkWhenFightingUnderWaterMobGoal extends Goal {
        private final Guard guard;
        private PHASES phase = PHASES.SWIM_DOWN;


        public SinkWhenFightingUnderWaterMobGoal(Guard guard) {
            this.guard = guard;
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.guard.getTarget();
            if (target == null)
                return false;
            return (this.guard.isInWater() && target.isInWater() && this.guard.getAirSupply() > 0) && !(this.guard.getMainHandItem().getItem() instanceof ProjectileWeaponItem);
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = this.guard.getTarget();
            if (target == null)
                return false;
            return (this.guard.isInWater() && target.isInWater()) && !(this.guard.getMainHandItem().getItem() instanceof ProjectileWeaponItem) && this.guard.getAirSupply() > 0;
        }

        @Override
        public void stop() {
            this.guard.setPose(Pose.STANDING);
        }

        @Override
        public void tick() {
            LivingEntity target = this.guard.getTarget();
            if (target == null)
                return;
            this.guard.getLookControl().setLookAt(target, 30.0F, 30.0F);
            this.guard.lookAt(target, 30.0F, 30.0F);
            this.guard.getNavigation().moveTo(target, 1.0D);
            if (this.phase == PHASES.SWIM_UP) {
                this.guard.setPose(Pose.STANDING);
                this.guard.setDeltaMovement(0, 0.1D, 0);
                if (this.guard.getAirSupply() >= (this.guard.getMaxAirSupply() / 2)) {
                    this.phase = PHASES.SWIM_DOWN;
                }
            }
            if (this.phase == PHASES.SWIM_DOWN) {
                if (this.guard.getAirSupply() > (this.guard.getMaxAirSupply() / 10)) {
                    if (this.guard.getY() - target.getY() > 1) {
                        this.guard.setPose(Pose.SWIMMING);
                    }
                } else {
                    this.guard.setDeltaMovement(0, 0, 0);
                    this.phase = PHASES.SWIM_UP;
                }
            }
        }

        public enum PHASES {
            SWIM_DOWN, SWIM_UP;
        }
    }

    public static class PassiveMobSpearUseGoal<T extends Guard> extends Goal {
        static final double MAX_FLEEING_TIME = reducedTickDelay(100);
        private final T mob;
        private SpearUseState state;
        double speedModifierWhenCharging;
        double speedModifierWhenRepositioning;
        float approachDistanceSq;
        float targetInRangeRadiusSq;

        public PassiveMobSpearUseGoal(T mob, double speedModifierWhenCharging, double speedModifierWhenRepositioning, float attackRadius, float targetInRange) {
            this.mob = mob;
            this.speedModifierWhenCharging = speedModifierWhenCharging;
            this.speedModifierWhenRepositioning = speedModifierWhenRepositioning;
            this.approachDistanceSq = attackRadius * attackRadius;
            this.targetInRangeRadiusSq = targetInRange * targetInRange;
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return this.ableToAttack() && !this.mob.isUsingItem() && !RangedCrossbowAttackPassiveGoal.friendlyInLineOfSight(this.mob);
        }

        private boolean ableToAttack() {
            return this.mob.getTarget() != null && this.mob.getMainHandItem().has(DataComponents.KINETIC_WEAPON);
        }

        private int getKineticWeaponUseDuration() {
            int i = Optional.ofNullable(this.mob.getMainHandItem().get(DataComponents.KINETIC_WEAPON)).map(KineticWeapon::computeDamageUseDuration).orElse(0);
            return reducedTickDelay(i);
        }

        @Override
        public boolean canContinueToUse() {
            return this.state != null && !this.state.done && this.ableToAttack() && !RangedCrossbowAttackPassiveGoal.friendlyInLineOfSight(this.mob);
        }

        @Override
        public void start() {
            super.start();
            this.mob.setAggressive(true);
            this.state = new SpearUseState();
        }

        @Override
        public void stop() {
            super.stop();
            this.mob.getNavigation().stop();
            this.mob.setAggressive(false);
            this.state = null;
            this.mob.stopUsingItem();
        }

        @Override
        public void tick() {
            if (this.state != null) {
                LivingEntity livingentity = this.mob.getTarget();
                double d0 = this.mob.distanceToSqr(livingentity.getX(), livingentity.getY(), livingentity.getZ());
                Entity entity = this.mob.getRootVehicle();
                float f = 1.0F;
                if (entity instanceof Mob) {
                    f = 1.4F;
                }

                int i = this.mob.isPassenger() ? 2 : 0;
                this.mob.lookAt(livingentity, 30.0F, 30.0F);
                this.mob.getLookControl().setLookAt(livingentity, 30.0F, 30.0F);
                if (this.state.notEngagedYet()) {
                    if (d0 > this.approachDistanceSq && !RangedCrossbowAttackPassiveGoal.friendlyInLineOfSight(this.mob)) {
                        this.mob.getNavigation().moveTo(livingentity, f * this.speedModifierWhenRepositioning);
                        return;
                    }

                    this.state.startEngagement(this.getKineticWeaponUseDuration());
                    this.mob.startUsingItem(InteractionHand.MAIN_HAND);
                }

                if (this.state.tickAndCheckEngagement()) {
                    this.mob.stopUsingItem();
                    double d1 = Math.sqrt(d0);
                    this.state.awayPos = LandRandomPos.getPosAway(this.mob, Math.max(0.0, 9 + i - d1), Math.max(1.0, 11 + i - d1), 7, livingentity.position());
                    this.state.fleeingTime = 1;
                }

                if (!this.state.tickAndCheckFleeing()) {
                    if (this.state.awayPos != null) {
                        this.mob.getNavigation().moveTo(this.state.awayPos.x, this.state.awayPos.y, this.state.awayPos.z, f * this.speedModifierWhenRepositioning);
                        if (this.mob.getNavigation().isDone()) {
                            if (this.state.fleeingTime > 0) {
                                this.state.done = true;
                                return;
                            }

                            this.state.awayPos = null;
                        }
                    } else {
                        this.mob.getNavigation().moveTo(livingentity, f * this.speedModifierWhenCharging);
                        if (d0 < this.targetInRangeRadiusSq || this.mob.getNavigation().isDone()) {
                            double d2 = Math.sqrt(d0);
                            this.state.awayPos = LandRandomPos.getPosAway(this.mob, 6 + i - d2, 7 + i - d2, 7, livingentity.position());
                        }
                    }
                }
            }
        }

        public static class SpearUseState {
            private int engageTime = -1;
            int fleeingTime = -1;
            @org.jspecify.annotations.Nullable
            Vec3 awayPos;
            boolean done = false;

            public boolean notEngagedYet() {
                return this.engageTime < 0;
            }

            public void startEngagement(int engageTime) {
                this.engageTime = engageTime;
            }

            public boolean tickAndCheckEngagement() {
                if (this.engageTime > 0) {
                    this.engageTime--;
                    if (this.engageTime == 0) {
                        return true;
                    }
                }

                return false;
            }

            public boolean tickAndCheckFleeing() {
                if (this.fleeingTime > 0) {
                    this.fleeingTime++;
                    if (this.fleeingTime > MAX_FLEEING_TIME) {
                        this.done = true;
                        return true;
                    }
                }

                return false;
            }
        }
    }

    public static class GuardGroundPathNavigation extends GroundPathNavigation {
        private final Guard guard;

        public GuardGroundPathNavigation(Guard guard, Level level) {
            super(guard, level);
            this.guard = guard;
        }

        @Override
        public boolean isDone() {
            return (guard.isPatrolling() && guard.getTarget() == null && guard.blockPosition().equals(guard.getPatrolPos())) || super.isDone();
        }

        @Override
        protected boolean canMoveDirectly(Vec3 startPos, Vec3 stopPos) {
            return this.mob.isInLiquid() ? isClearForMovementBetween(this.mob, startPos, stopPos, false) : super.canMoveDirectly(startPos, stopPos);
        }
    }
}