package com.mfqm.morefunquicksandmod;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.FileWatcher;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.apache.commons.lang3.tuple.Pair;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

public final class ModConfig {
    public static final ServerConfig SERVER;
    public static final ForgeConfigSpec SERVER_SPEC;
    public static final ClientConfig CLIENT;
    public static final ForgeConfigSpec CLIENT_SPEC;
    public static final CommonConfig COMMON;
    public static final ForgeConfigSpec COMMON_SPEC;

    static {
        Pair<ServerConfig, ForgeConfigSpec> serverPair = new ForgeConfigSpec.Builder().configure(ServerConfig::new);
        SERVER = serverPair.getLeft();
        SERVER_SPEC = serverPair.getRight();

        Pair<ClientConfig, ForgeConfigSpec> clientPair = new ForgeConfigSpec.Builder().configure(ClientConfig::new);
        CLIENT = clientPair.getLeft();
        CLIENT_SPEC = clientPair.getRight();

        Pair<CommonConfig, ForgeConfigSpec> commonPair = new ForgeConfigSpec.Builder().configure(CommonConfig::new);
        COMMON = commonPair.getLeft();
        COMMON_SPEC = commonPair.getRight();
    }

    public static final class ServerConfig {
        // Worldgen toggles (~33 entries)
        public final ForgeConfigSpec.BooleanValue genMud;
        public final ForgeConfigSpec.BooleanValue genMire;
        public final ForgeConfigSpec.BooleanValue genDeepMud;
        public final ForgeConfigSpec.BooleanValue genLiquidMire;
        public final ForgeConfigSpec.BooleanValue genMoor;
        public final ForgeConfigSpec.BooleanValue genBog;
        public final ForgeConfigSpec.BooleanValue genMorass;
        public final ForgeConfigSpec.BooleanValue genQuicksand;
        public final ForgeConfigSpec.BooleanValue genSoftQuicksand;
        public final ForgeConfigSpec.BooleanValue genSoftQuicksandForest;
        public final ForgeConfigSpec.BooleanValue genJungleQuicksand;
        public final ForgeConfigSpec.BooleanValue genSinkingSand;
        public final ForgeConfigSpec.BooleanValue genSoftSnow;
        public final ForgeConfigSpec.BooleanValue genHardenedClay;
        public final ForgeConfigSpec.BooleanValue genSinkingClay;
        public final ForgeConfigSpec.BooleanValue genLarvae;
        public final ForgeConfigSpec.BooleanValue genWeb;
        public final ForgeConfigSpec.BooleanValue genWebSpawner;
        public final ForgeConfigSpec.BooleanValue genTar;
        public final ForgeConfigSpec.BooleanValue genSlime;
        public final ForgeConfigSpec.BooleanValue genCorruptedSand;
        public final ForgeConfigSpec.BooleanValue genMeat;
        public final ForgeConfigSpec.BooleanValue genMeatSwallow;
        public final ForgeConfigSpec.BooleanValue genWastePit;
        public final ForgeConfigSpec.BooleanValue genMucusBlossom;
        public final ForgeConfigSpec.BooleanValue genMoss;
        public final ForgeConfigSpec.BooleanValue genBrownClay;
        public final ForgeConfigSpec.BooleanValue genMineralClay;
        public final ForgeConfigSpec.BooleanValue genWax;
        public final ForgeConfigSpec.BooleanValue genBeeHive;
        public final ForgeConfigSpec.BooleanValue genNetherHoney;
        public final ForgeConfigSpec.BooleanValue genGravelPit;
        public final ForgeConfigSpec.BooleanValue genDesertTombs;
        public final ForgeConfigSpec.BooleanValue genHardenedClayPath;
        public final ForgeConfigSpec.BooleanValue genNetherWastePit;
        public final ForgeConfigSpec.BooleanValue genTempleQuicksand;
        public final ForgeConfigSpec.BooleanValue genMarshReforming;
        public final ForgeConfigSpec.BooleanValue customSwampWaterColor;
        public final ForgeConfigSpec.BooleanValue enableCustomSlimes;
        public final ForgeConfigSpec.BooleanValue enableHandRescue;
        public final ForgeConfigSpec.IntValue altitudeShift;

        // Mob spawn toggles
        public final ForgeConfigSpec.BooleanValue spawnVoreSlime;
        public final ForgeConfigSpec.BooleanValue spawnMuddyBlob;
        public final ForgeConfigSpec.BooleanValue spawnSandBlob;
        public final ForgeConfigSpec.BooleanValue spawnTarSlime;

        // Runtime recipe/acquisition toggles; never omit registrations or datagen output.
        public final ForgeConfigSpec.BooleanValue enableWadingBoots;
        public final ForgeConfigSpec.BooleanValue enableLongStick;
        public final ForgeConfigSpec.BooleanValue enableRope;
        public final ForgeConfigSpec.BooleanValue enableGrapplingHook;
        public final ForgeConfigSpec.BooleanValue enableLifeJacket;
        public final ForgeConfigSpec.BooleanValue enableGasMask;
        public final ForgeConfigSpec.BooleanValue enableSinkingPotion;
        public final ForgeConfigSpec.BooleanValue enableLiqGun;

        // Option toggles
        public final ForgeConfigSpec.BooleanValue hotTar;
        public final ForgeConfigSpec.BooleanValue tentaclesInFlesh;
        public final ForgeConfigSpec.BooleanValue mudTentacles;
        public final ForgeConfigSpec.BooleanValue gasSlurry;
        public final ForgeConfigSpec.BooleanValue bubblesOnSurface;
        public final ForgeConfigSpec.BooleanValue tarTreads;
        public final ForgeConfigSpec.BooleanValue hookAsRider;
        public final ForgeConfigSpec.BooleanValue realisticSuffocation;
        public final ForgeConfigSpec.BooleanValue realisticMobSuffocation;
        public final ForgeConfigSpec.BooleanValue realisticBoots;
        public final ForgeConfigSpec.BooleanValue realisticArmor;
        public final ForgeConfigSpec.BooleanValue weightCalc;
        public final ForgeConfigSpec.DoubleValue damageMultiplier;
        public final ForgeConfigSpec.BooleanValue adhesiveBonds;
        public final ForgeConfigSpec.BooleanValue creativeGroundPhysics;
        public final ForgeConfigSpec.DoubleValue glueBondDistance, honeyBondDistance, tarBondDistance, slimeBondDistance, mudBondDistance;
        public final ForgeConfigSpec.DoubleValue glueActivityRadius, honeyActivityRadius, tarActivityRadius, slimeActivityRadius, mudActivityRadius, boardActivityRadius;
        public final ForgeConfigSpec.DoubleValue bootLossChance;
        public final ForgeConfigSpec.DoubleValue glueVerticalDistance,honeyVerticalDistance,tarVerticalDistance,slimeVerticalDistance,boardVerticalDistance;
        public final ForgeConfigSpec.DoubleValue glueViscosityMultiplier, boardViscosityMultiplier, tarViscosityMultiplier, honeyViscosityMultiplier, slimeViscosityMultiplier;
        public final ForgeConfigSpec.DoubleValue glueHookResistanceMultiplier, boardHookResistanceMultiplier, tarHookResistanceMultiplier, honeyHookResistanceMultiplier, slimeHookResistanceMultiplier;
        public final ForgeConfigSpec.BooleanValue residualStickyDrag;
        public final ForgeConfigSpec.DoubleValue residualDragMultiplier;
        public final ForgeConfigSpec.BooleanValue residualJumpReduction;
        public final ForgeConfigSpec.DoubleValue residualJumpMultiplier;
        public final ForgeConfigSpec.DoubleValue glueResidualDragMultiplier, boardResidualDragMultiplier, tarResidualDragMultiplier, honeyResidualDragMultiplier, slimeResidualDragMultiplier;
        public final ForgeConfigSpec.BooleanValue persistentSoleResidue;
        public final ForgeConfigSpec.BooleanValue genGluePools, genStickyBoards;
        public final ForgeConfigSpec.BooleanValue genJungleTempleStickyBoards, genDesertPyramidStickyBoards, genStrongholdStickyBoards, genMineshaftDungeonStickyBoards;
        public final ForgeConfigSpec.IntValue jungleTempleStickyBoardChance, jungleTempleStickyBoardMin, jungleTempleStickyBoardMax;
        public final ForgeConfigSpec.IntValue desertPyramidStickyBoardChance, desertPyramidStickyBoardMin, desertPyramidStickyBoardMax;
        public final ForgeConfigSpec.IntValue strongholdStickyBoardChance, strongholdStickyBoardMin, strongholdStickyBoardMax;
        public final ForgeConfigSpec.IntValue mineshaftStickyBoardChance, mineshaftStickyBoardMin, mineshaftStickyBoardMax;
        public final ForgeConfigSpec.IntValue dungeonStickyBoardChance, dungeonStickyBoardMin, dungeonStickyBoardMax;
        public final ForgeConfigSpec.IntValue concealedStickyBoardChance;
        public final ForgeConfigSpec.DoubleValue quicksandGenMultiplier, webNestGenMultiplier;
        public final ForgeConfigSpec.IntValue gluePoolChance;
        public final ForgeConfigSpec.IntValue gluePoolShallowDepth, gluePoolMinDeepDepth, gluePoolMaxDeepDepth;

        ServerConfig(ForgeConfigSpec.Builder builder) {
            builder.push("adhesive");
            adhesiveBonds = builder.define("adhesiveBonds", true);
            glueVerticalDistance=builder.defineInRange("glueVerticalDistance",4.,.25,16);
            honeyVerticalDistance=builder.defineInRange("honeyVerticalDistance",2.7,.25,16);
            slimeVerticalDistance=builder.defineInRange("slimeVerticalDistance",2.7,.25,16);
            tarVerticalDistance=builder.defineInRange("tarVerticalDistance",2.,.25,16);
            boardVerticalDistance=builder.defineInRange("boardVerticalDistance",2.,.25,16);
            creativeGroundPhysics = builder.comment("Apply trapping physics to grounded creative players; flying and spectator players remain exempt")
                    .define("creativeGroundPhysics", true);
            glueBondDistance = builder.defineInRange("glueBondDistance", 2.5, .25, 8);
            honeyBondDistance = builder.defineInRange("honeyBondDistance", 1.8, .25, 8);
            tarBondDistance = builder.defineInRange("tarBondDistance", 1.2, .25, 8);
            slimeBondDistance = builder.defineInRange("slimeBondDistance", 1.8, .25, 8);
            mudBondDistance = builder.defineInRange("mudBondDistance", .8, .25, 8);
            glueActivityRadius = builder.defineInRange("glueActivityRadius", 1.2, .1, 4);
            honeyActivityRadius = builder.defineInRange("honeyActivityRadius", 1., .1, 4);
            tarActivityRadius = builder.defineInRange("tarActivityRadius", .8, .1, 4);
            slimeActivityRadius = builder.defineInRange("slimeActivityRadius", 1., .1, 4);
            mudActivityRadius = builder.defineInRange("mudActivityRadius", .6, .1, 4);
            boardActivityRadius = builder.defineInRange("boardActivityRadius", .7, .1, 4);
            bootLossChance = builder.comment("One roll per glue/board episode, only on forceful pull or break").defineInRange("bootLossChance", .1, 0, 1);
            genGluePools = builder.define("genGluePools", true);
            genStickyBoards = builder.define("genStickyBoards", true);
            gluePoolChance = builder.comment("One candidate per this many eligible chunks").defineInRange("gluePoolChance", 24, 1, 10000);
            gluePoolShallowDepth = builder.defineInRange("gluePoolShallowDepth", 1, 1, 8);
            gluePoolMinDeepDepth = builder.defineInRange("gluePoolMinDeepDepth", 3, 1, 8);
            gluePoolMaxDeepDepth = builder.defineInRange("gluePoolMaxDeepDepth", 4, 1, 8);
            glueViscosityMultiplier = builder.defineInRange("glueViscosityMultiplier", 1.0, 0.1, 10.0);
            boardViscosityMultiplier = builder.defineInRange("boardViscosityMultiplier", 1.0, 0.1, 10.0);
            tarViscosityMultiplier = builder.defineInRange("tarViscosityMultiplier", 1.0, 0.1, 10.0);
            honeyViscosityMultiplier = builder.defineInRange("honeyViscosityMultiplier", 1.0, 0.1, 10.0);
            slimeViscosityMultiplier = builder.defineInRange("slimeViscosityMultiplier", 1.0, 0.1, 10.0);
            glueHookResistanceMultiplier = builder.comment("Hook/rope pull resistance multiplier; 0 disables hook/rope escape")
                    .defineInRange("glueHookResistanceMultiplier", 1.0, 0.0, 100.0);
            boardHookResistanceMultiplier = builder.comment("Hook/rope pull resistance multiplier; 0 disables hook/rope escape")
                    .defineInRange("boardHookResistanceMultiplier", 1.0, 0.0, 100.0);
            tarHookResistanceMultiplier = builder.comment("Hook/rope pull resistance multiplier; 0 disables hook/rope escape")
                    .defineInRange("tarHookResistanceMultiplier", 1.0, 0.0, 100.0);
            honeyHookResistanceMultiplier = builder.comment("Hook/rope pull resistance multiplier; 0 disables hook/rope escape")
                    .defineInRange("honeyHookResistanceMultiplier", 1.0, 0.0, 100.0);
            slimeHookResistanceMultiplier = builder.comment("Hook/rope pull resistance multiplier; 0 disables hook/rope escape")
                    .defineInRange("slimeHookResistanceMultiplier", 1.0, 0.0, 100.0);
            residualStickyDrag = builder.comment("Apply residual sticky drag on footwear after leaving sticky media")
                    .define("residualStickyDrag", true);
            residualDragMultiplier = builder.defineInRange("residualDragMultiplier", 1.0, 0.0, 2.0);
            residualJumpReduction = builder.comment("Reduce ground jump height while sticky residue remains on footwear")
                    .define("residualJumpReduction", true);
            residualJumpMultiplier = builder.comment("Global multiplier for residual sole jump height reduction (0.0-2.0, default 1.0)")
                    .defineInRange("residualJumpMultiplier", 1.0, 0.0, 2.0);
            glueResidualDragMultiplier = builder.comment("Per-material multiplier for glue sole residue drag and jump penalty (0.0-3.0, default 1.0)")
                    .defineInRange("glueResidualDragMultiplier", 1.0, 0.0, 3.0);
            boardResidualDragMultiplier = builder.comment("Per-material multiplier for sticky-board sole residue drag and jump penalty (0.0-3.0, default 1.0)")
                    .defineInRange("boardResidualDragMultiplier", 1.0, 0.0, 3.0);
            tarResidualDragMultiplier = builder.comment("Per-material multiplier for tar sole residue drag and jump penalty (0.0-3.0, default 1.0)")
                    .defineInRange("tarResidualDragMultiplier", 1.0, 0.0, 3.0);
            honeyResidualDragMultiplier = builder.comment("Per-material multiplier for honey sole residue drag and jump penalty (0.0-3.0, default 1.0)")
                    .defineInRange("honeyResidualDragMultiplier", 1.0, 0.0, 3.0);
            slimeResidualDragMultiplier = builder.comment("Per-material multiplier for sinking slime and mucus sole residue drag and jump penalty (0.0-3.0, default 1.0)")
                    .defineInRange("slimeResidualDragMultiplier", 1.0, 0.0, 3.0);
            persistentSoleResidue = builder.comment("Keep sticky sole residue, drag, footprints, and sole-level coating until washed off in water or rain instead of wearing off while walking")
                    .define("persistentSoleResidue", true);
            genJungleTempleStickyBoards = builder.define("genJungleTempleStickyBoards", true);
            genDesertPyramidStickyBoards = builder.define("genDesertPyramidStickyBoards", true);
            genStrongholdStickyBoards = builder.define("genStrongholdStickyBoards", true);
            genMineshaftDungeonStickyBoards = builder.define("genMineshaftDungeonStickyBoards", true);
            jungleTempleStickyBoardChance = builder.comment("Percent chance (0-100) for a jungle temple to receive sticky boards")
                    .defineInRange("jungleTempleStickyBoardChance", 100, 0, 100);
            jungleTempleStickyBoardMin = builder.defineInRange("jungleTempleStickyBoardMin", 2, 0, 64);
            jungleTempleStickyBoardMax = builder.defineInRange("jungleTempleStickyBoardMax", 4, 0, 64);
            desertPyramidStickyBoardChance = builder.comment("Percent chance (0-100) for a desert pyramid to receive sticky boards")
                    .defineInRange("desertPyramidStickyBoardChance", 100, 0, 100);
            desertPyramidStickyBoardMin = builder.defineInRange("desertPyramidStickyBoardMin", 2, 0, 64);
            desertPyramidStickyBoardMax = builder.defineInRange("desertPyramidStickyBoardMax", 4, 0, 64);
            strongholdStickyBoardChance = builder.comment("Percent chance (0-100) for a stronghold to receive sticky boards")
                    .defineInRange("strongholdStickyBoardChance", 100, 0, 100);
            strongholdStickyBoardMin = builder.defineInRange("strongholdStickyBoardMin", 8, 0, 64);
            strongholdStickyBoardMax = builder.defineInRange("strongholdStickyBoardMax", 16, 0, 64);
            mineshaftStickyBoardChance = builder.comment("Percent chance (0-100) for a mineshaft to receive sticky boards")
                    .defineInRange("mineshaftStickyBoardChance", 100, 0, 100);
            mineshaftStickyBoardMin = builder.defineInRange("mineshaftStickyBoardMin", 6, 0, 64);
            mineshaftStickyBoardMax = builder.defineInRange("mineshaftStickyBoardMax", 12, 0, 64);
            dungeonStickyBoardChance = builder.comment("Percent chance (0-100) for a monster dungeon to receive sticky boards")
                    .defineInRange("dungeonStickyBoardChance", 40, 0, 100);
            dungeonStickyBoardMin = builder.defineInRange("dungeonStickyBoardMin", 1, 0, 64);
            dungeonStickyBoardMax = builder.defineInRange("dungeonStickyBoardMax", 2, 0, 64);
            concealedStickyBoardChance = builder.comment("Percent chance (0-100) for naturally generated structure sticky boards to start concealed until stepped on")
                    .defineInRange("concealedStickyBoardChance", 30, 0, 100);
            builder.pop();
            builder.push("worldgen");
            genMud = builder.comment("Generate Mud in swamps").define("genMud", true);
            genMire = builder.comment("Generate Mire in swamps").define("genMire", true);
            genDeepMud = builder.comment("Generate deep mud in swamps").define("genDeepMud", true);
            genLiquidMire = builder.comment("Generate Liquid Mire in swamps").define("genLiquidMire", true);
            genMoor = builder.comment("Generate Moor in marsh").define("genMoor", true);
            genBog = builder.comment("Generate Bog in swamps").define("genBog", true);
            genMorass = builder.comment("Generate Peat Bogs").define("genMorass", true);
            genQuicksand = builder.comment("Generate Quicksand in desert").define("genQuicksand", true);
            genSoftQuicksand = builder.comment("Generate Soft Quicksand in jungle").define("genSoftQuicksand", true);
            genSoftQuicksandForest = builder.comment("Generate rare Soft Quicksand in forest").define("genSoftQuicksandForest", true);
            genJungleQuicksand = builder.comment("Generate Jungle Quicksand").define("genJungleQuicksand", true);
            genSinkingSand = builder.comment("Generate Dry Quicksand pits in desert").define("genSinkingSand", true);
            genSoftSnow = builder.comment("Generate Soft Snow").define("genSoftSnow", true);
            genHardenedClay = builder.comment("Generate Hardened Clay").define("genHardenedClay", true);
            genHardenedClayPath = builder.comment("Generate Hardened Clay paths in jungles").define("genHardenedClayPath", true);
            genSinkingClay = builder.comment("Generate Sinking Clay pits").define("genSinkingClay", true);
            genLarvae = builder.comment("Generate Larvae Pits").define("genLarvae", true);
            genWeb = builder.comment("Generate Webbing Nests").define("genWeb", true);
            genWebSpawner = builder.comment("Generate Spider Spawners in nests").define("genWebSpawner", true);
            genTar = builder.comment("Generate Tar pits").define("genTar", true);
            genSlime = builder.comment("Generate Sinking Slime pits").define("genSlime", true);
            genCorruptedSand = builder.comment("Generate Corrupted Sands in Nether").define("genCorruptedSand", true);
            genMeat = builder.comment("Generate Fleshy Pits in Nether").define("genMeat", true);
            genMeatSwallow = builder.comment("Generate Swallowing Flesh in Nether").define("genMeatSwallow", true);
            genWastePit = builder.comment("Generate slurry pits in Wasteland").define("genWastePit", true);
            genMucusBlossom = builder.comment("Generate Mucus Blossom in jungle").define("genMucusBlossom", true);
            genMoss = builder.comment("Generate Tangleroot Moss in swamps").define("genMoss", true);
            genBrownClay = builder.comment("Generate Brown Clay pits").define("genBrownClay", true);
            genMineralClay = builder.comment("Generate Mineral Clay pits").define("genMineralClay", true);
            genWax = builder.comment("Generate Wax Trees in jungle").define("genWax", true);
            genBeeHive = builder.comment("Generate Bee Hives").define("genBeeHive", true);
            genNetherHoney = builder.comment("Generate Honey in Nether").define("genNetherHoney", true);
            genGravelPit = builder.comment("Generate natural gravel pits").define("genGravelPit", true);
            genDesertTombs = builder.comment("Generate Desert Tombs").define("genDesertTombs", true);
            genNetherWastePit = builder.comment("Generate waste traps in the Nether, separately from Wasteland slurry").define("genNetherWastePit", true);
            genTempleQuicksand = builder.comment("Replace desert temple TNT traps with quicksand").define("genTempleQuicksand", true);
            genMarshReforming = builder.comment("Apply MFQM marsh terrain to compatible biomes").define("genMarshReforming", true);
            customSwampWaterColor = builder.comment("Use the original muddy swamp water color").define("customSwampWaterColor", true);
            altitudeShift = builder.comment("Legacy water-level reference; 62 preserves the normal placement baseline").defineInRange("altitudeShift", 62, -64, 320);
            quicksandGenMultiplier = builder.comment("Global generation frequency multiplier for natural quicksand, mud, and trap pits (0.0 disables, default 0.45)")
                    .defineInRange("quicksandGenMultiplier", 0.45, 0.0, 4.0);
            webNestGenMultiplier = builder.comment("Generation frequency multiplier for forest and jungle dense-web nests (0.0 disables, default 0.25)")
                    .defineInRange("webNestGenMultiplier", 0.25, 0.0, 4.0);
            builder.pop();

            builder.push("mobs");
            enableCustomSlimes = builder.comment("Enable custom slime and blob spawning").define("enableCustomSlimes", true);
            spawnVoreSlime = builder.comment("Spawn Vore Slime in caves").define("spawnVoreSlime", true);
            spawnMuddyBlob = builder.comment("Spawn Muddy Blob in swamps").define("spawnMuddyBlob", true);
            spawnSandBlob = builder.comment("Spawn Sand Blob in desert").define("spawnSandBlob", true);
            spawnTarSlime = builder.comment("Spawn Tar Slime near tar pits").define("spawnTarSlime", true);
            builder.pop();

            builder.push("items");
            enableWadingBoots = builder.comment("Enable Wading Boots recipe").define("enableWadingBoots", true);
            enableLongStick = builder.comment("Enable Long Stick recipe").define("enableLongStick", true);
            enableRope = builder.comment("Enable Rope recipe").define("enableRope", true);
            enableGrapplingHook = builder.comment("Enable Grappling Hook recipe").define("enableGrapplingHook", true);
            enableLifeJacket = builder.comment("Enable Life Jacket recipe").define("enableLifeJacket", true);
            enableGasMask = builder.comment("Enable Gas Mask recipe").define("enableGasMask", true);
            enableSinkingPotion = builder.comment("Enable Sinking Potion recipe").define("enableSinkingPotion", true);
            enableLiqGun = builder.comment("Enable Liquid Gun recipe").define("enableLiqGun", true);
            builder.pop();

            builder.push("options");
            hotTar = builder.comment("Make Tar deal heat damage").define("hotTar", true);
            tentaclesInFlesh = builder.comment("Spawn tentacles in fleshy pits").define("tentaclesInFlesh", true);
            mudTentacles = builder.comment("Spawn tentacles in mud and quicksand").define("mudTentacles", true);
            gasSlurry = builder.comment("Enable gas effects for Slurry").define("gasSlurry", true);
            bubblesOnSurface = builder.comment("Spawn bubbles on quicksand surface").define("bubblesOnSurface", true);
            tarTreads = builder.comment("Enable tar treads effect").define("tarTreads", true);
            hookAsRider = builder.comment("Allow the original hook riding interaction").define("hookAsRider", true);
            enableHandRescue = builder.comment("Allow empty-handed rescue of players and sneaking rescue of mobs").define("enableHandRescue", true);
            realisticSuffocation = builder.comment("Realistic player suffocation").define("realisticSuffocation", true);
            realisticMobSuffocation = builder.comment("Realistic mob suffocation").define("realisticMobSuffocation", true);
            realisticBoots = builder.comment("Realistic boots relations").define("realisticBoots", true);
            realisticArmor = builder.comment("Realistic armor relations").define("realisticArmor", true);
            weightCalc = builder.comment("Calculate inventory weight").define("weightCalc", true);
            damageMultiplier = builder.comment("Drowning damage multiplier").defineInRange("damageMultiplier", 1.0, 0.0, 100.0);
            builder.pop();
        }
    }

    public enum YsmMode { AUTO, FORCE, OFF }

    public static final class ClientConfig {
        public final ForgeConfigSpec.EnumValue<YsmMode> ysmCompatibility;
        public final ForgeConfigSpec.BooleanValue ysmCoating;
        public final ForgeConfigSpec.BooleanValue forceFirstPerson;
        public final ForgeConfigSpec.BooleanValue coverPlayerWithMud;
        public final ForgeConfigSpec.BooleanValue customAirHud;
        public final ForgeConfigSpec.BooleanValue struggleHint;
        public final ForgeConfigSpec.BooleanValue quicksandOpacity;
        public final ForgeConfigSpec.BooleanValue bubbleEffects;
        public final ForgeConfigSpec.BooleanValue tarTreadsEffect;
        public final ForgeConfigSpec.BooleanValue struggleAnimation, struggleCamera, adhesiveTethers;
        public final ForgeConfigSpec.BooleanValue ysmStruggleAnimation, playerAnimatorCompatibility;
        public final ForgeConfigSpec.BooleanValue stickyFootprints;
        public final ForgeConfigSpec.BooleanValue enableStruggleKey;
        public final ForgeConfigSpec.BooleanValue glueCoating3d;
        public final ForgeConfigSpec.DoubleValue coatingOpacity,coatingThickness;
        public final ForgeConfigSpec.IntValue strandDisplayLimit,strandDensity;
        public final java.util.Map<String,MaterialVisuals> materialVisuals;
        public record MaterialVisuals(ForgeConfigSpec.DoubleValue opacity,ForgeConfigSpec.DoubleValue thickness,ForgeConfigSpec.IntValue strands){}
        public MaterialVisuals visuals(String family){return materialVisuals.get(family);}

        ClientConfig(ForgeConfigSpec.Builder builder) {
            builder.push("controls");
            enableStruggleKey = builder.comment("Enable the dedicated struggle keybinding (rebindable in Controls -> Key Binds; when sharing the offhand-swap key it only overrides swap while trapped)")
                    .define("enableStruggleKey", true);
            builder.pop();
            builder.push("hud");
            forceFirstPerson = builder.comment("Force first-person camera in deep quicksand").define("forceFirstPerson", true);
            coverPlayerWithMud = builder.comment("Cover player model with mud texture").define("coverPlayerWithMud", true);
            customAirHud = builder.comment("Use custom air HUD when sinking").define("customAirHud", true);
            struggleHint = builder.comment("Show a subtle HUD prompt with your current struggle keybinding while trapped")
                    .define("struggleHint", true);
            builder.pop();

            builder.push("rendering");
            ysmCompatibility = builder.comment("Yes Steve Model compatibility. AUTO detects per player, FORCE suppresses vanilla overlays for all players, OFF disables the bridge")
                    .defineEnum("ysmCompatibility", YsmMode.AUTO);
            ysmCoating = builder.comment("Experimental mud and adhesive coatings that follow supported YSM 2.6.5 player meshes")
                    .define("ysmCoating", true);
            ysmStruggleAnimation = builder.comment("Apply procedural trapped/struggle body motion to supported YSM 2.6.5 models")
                    .define("ysmStruggleAnimation", true);
            playerAnimatorCompatibility = builder.comment("Use PlayerAnimator keyframe struggle animations when the playeranimator mod is installed")
                    .define("playerAnimatorCompatibility", true);
            quicksandOpacity = builder.comment("Render quicksand blocks as opaque").define("quicksandOpacity", false);
            bubbleEffects = builder.comment("Render surface bubble particles").define("bubbleEffects", true);
            tarTreadsEffect = builder.comment("Render tar treads visual").define("tarTreadsEffect", true);
            struggleAnimation = builder.define("struggleAnimation", true);
            struggleCamera = builder.comment("Subtle camera movement during accepted struggle actions").define("struggleCamera", true);
            adhesiveTethers = builder.define("adhesiveTethers", true);
            stickyFootprints = builder.comment("Render sticky footprints when walking with adhesive residue on feet")
                    .define("stickyFootprints", true);
            // Keep the existing saved key; it now controls 3D residue for every material.
            glueCoating3d = builder.comment("Subtle surface relief on skin-following residue films; disable for smooth films")
                    .define("glueCoating3d", true);
            coatingOpacity=builder.comment("Client only: source opacity multiplier; zero hides residue").defineInRange("coatingOpacity",1.,0,2);
            coatingThickness=builder.comment("Client only: thin-film micro-relief multiplier; zero uses a smooth skin surface").defineInRange("coatingThickness",1.,0,3);
            strandDisplayLimit=builder.comment("Client only: maximum visible contact groups per target; each contains strandDensity independent strands, physics unchanged").defineInRange("strandDisplayLimit",64,0,64);
            strandDensity=builder.comment("Client only: base strands per contact, 1-128; default target budget 512, maximum 8192. Fresh contact density adapts up to 4x inside this budget; high values increase rendering cost, not physics").defineInRange("strandDensity",8,1,128);
            var visuals=new java.util.LinkedHashMap<String,MaterialVisuals>();
            for(String family:new String[]{"glue","tar","honey","slime","mud"}) {
                builder.push(family+"Visuals");
                visuals.put(family,new MaterialVisuals(builder.defineInRange("materialOpacity",1.,0,2),
                        builder.defineInRange("materialThickness",1.,0,3),builder.defineInRange("materialStrands",64,0,64)));
                builder.pop();
            }
            materialVisuals=java.util.Map.copyOf(visuals);
            builder.pop();
        }
    }

    public static final class CommonConfig {
        public final ForgeConfigSpec.BooleanValue biomesOPlenty;
        public final ForgeConfigSpec.BooleanValue defaultWorld;
        public final ForgeConfigSpec.BooleanValue twilightForest;
        public final ForgeConfigSpec.BooleanValue betweenlands;
        public final ForgeConfigSpec.BooleanValue abyssalcraft;
        public final ForgeConfigSpec.BooleanValue wildycraft;
        public final ForgeConfigSpec.BooleanValue adventOfAscension;
        public final ForgeConfigSpec.BooleanValue extraUtilities;
        public final ForgeConfigSpec.BooleanValue forceCustomWorldGen;
        CommonConfig(ForgeConfigSpec.Builder builder) {
            builder.push("compat");
            biomesOPlenty = builder.define("biomesOPlenty", true);
            defaultWorld = builder.define("defaultWorld", true);
            twilightForest = builder.define("twilightForest", true);
            betweenlands = builder.define("betweenlands", true);
            abyssalcraft = builder.define("abyssalcraft", true);
            wildycraft = builder.define("wildycraft", true);
            adventOfAscension = builder.define("adventOfAscension", true);
            extraUtilities = builder.define("extraUtilities", true);
            forceCustomWorldGen = builder.define("forceCustomWorldGen", false);
            builder.pop();
        }
    }

    static void register(IEventBus modEventBus) {
        modEventBus.addListener(ModConfig::onConfigLoading);
        modEventBus.addListener(ModConfig::onConfigReloading);
    }

    private static boolean isCheckMode() {
        return Boolean.getBoolean("mfqm.portChecks")
                || Boolean.getBoolean("mfqm.naturalGlueChecks")
                || Boolean.getBoolean("mfqm.clientChecks")
                || Boolean.getBoolean("mfqm.viscosityChecks")
                || Boolean.getBoolean("mfqm.shaderChecks")
                || Boolean.getBoolean("mfqm.coatingChecks")
                || Boolean.getBoolean("mfqm.adhesiveVisualChecks")
                || Boolean.getBoolean("mfqm.dynamicAdhesionChecks")
                || !System.getProperty("mfqm.persistencePhase", "").isEmpty();
    }

    private static void onConfigLoading(ModConfigEvent.Loading event) {
        if (!isCheckMode()) return;
        net.minecraftforge.fml.config.ModConfig config = event.getConfig();
        if (!MFQM.MOD_ID.equals(config.getModId())) return;
        silenceWatch(config);
        // Automated checks toggle config values rapidly; detach to a concurrent in-memory
        // snapshot so NightConfig autosave + FileWatcher never clobber in-flight check state.
        if (config.getSpec() instanceof ForgeConfigSpec spec && config.getConfigData() != null) {
            spec.setConfig(copyInMemory(config.getConfigData()));
            spec.afterReload();
        }
    }

    private static void onConfigReloading(ModConfigEvent.Reloading event) {
        if (!isCheckMode()) return;
        net.minecraftforge.fml.config.ModConfig config = event.getConfig();
        if (!MFQM.MOD_ID.equals(config.getModId())) return;
        silenceWatch(config);
    }

    private static void silenceWatch(net.minecraftforge.fml.config.ModConfig config) {
        Path path = config.getFullPath();
        if (path == null) return;
        try {
            // Keep the NightConfig entry intact so ConfigFileTypeHandler.unload removes it cleanly on shutdown.
            FileWatcher.defaultInstance().setWatch(path, () -> {});
        } catch (IOException | RuntimeException ignored) {
        }
    }

    private static CommentedConfig copyInMemory(UnmodifiableConfig source) {
        CommentedConfig copy = CommentedConfig.inMemoryConcurrent();
        for (UnmodifiableConfig.Entry entry : source.entrySet()) {
            Object value = entry.getRawValue();
            copy.set(List.of(entry.getKey()), value instanceof UnmodifiableConfig nested ? copyInMemory(nested) : value);
        }
        return copy;
    }

    private ModConfig() {}
}
