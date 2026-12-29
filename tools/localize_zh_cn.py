"""Rebuild complete Simplified Chinese, retaining legacy aliases and format tokens."""
import json
import re
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LANG = ROOT / "src/main/resources/assets/mfqm/lang"
SOUNDS_JSON = ROOT / "src/main/resources/assets/mfqm/sounds.json"
MOD_CONFIG = ROOT / "src/main/java/com/mfqm/morefunquicksandmod/ModConfig.java"

_JAVA_TOKEN_RE = re.compile(
    r'"""(?:\\.|[^\\])*?"""'
    r'|"(?:\\.|[^"\\])*"'
    r"|'(?:\\.|[^'\\])*'"
    r"|//[^\n]*"
    r"|/\*.*?\*/",
    re.DOTALL,
)
_DEFINE_KEY_RE = re.compile(r'\.define(?:InRange|Enum)?\(\s*"([^"]+)"')
_DEFINE_ENUM_RE = re.compile(r'\.defineEnum\(\s*"([^"]+)"\s*,\s*(?:[\w.]+\.)?([A-Z]\w*)\s*\.\s*\w+')
_ENUM_DECL_RE = re.compile(r'\benum\s+(\w+)\s*\{([^}]*)\}', re.DOTALL)

WORDS = {
    "More Fun Quicksand Mod": "更多趣味流沙", "MFQM stuff": "更多趣味流沙",
    "Mud": "泥潭", "Quicksand": "流沙", "Tar": "焦油", "Bog": "泥沼",
    "Mire": "黏稠泥潭", "Temp Morass Converter": "泥沼转化块", "Moor": "泥泽",
    "Slurry": "泥浆", "Slime Quicksand": "黏液流沙", "Jungle Quicksand": "丛林流沙",
    "Acid": "酸液", "Mucus": "黏液", "Chocolate": "巧克力", "Honey": "蜂蜜",
    "Corrupted Sand": "腐化沙", "Soft Snow": "松软积雪", "Soft Gravel": "松软砂砾",
    "Sinking Clay": "沉陷黏土", "Brown Clay": "褐色黏土", "Hardened Clay Path": "硬化黏土小径",
    "Larvae": "幼虫群", "Dense Webbing": "浓密蛛网", "Fleshy Pit": "血肉深坑",
    "Swallowing Flesh": "吞噬血肉", "Temp Vore Hole": "吞噬陷坑", "Poison Gas": "毒气",
    "Tangleroot Moss": "缠根苔藓", "Wax": "蜂蜡", "Wax Jungle Log": "蜡化丛林原木",
    "Solid Honey": "凝固蜂蜜", "Honeycomb": "蜂巢", "Chocolate Block": "巧克力块",
    "Plant Wall": "植生墙", "Smelling Blossom": "芳香花", "Tent Block": "帐篷块",
    "Peat": "泥炭", "Wet Peat": "湿泥炭", "Wax Leaves": "蜡化树叶", "Moor Grass": "泥泽草",
    "Gas Mask": "防毒面具", "Life Jacket": "救生衣", "Wading Boots": "涉水靴",
    "Long Stick": "长棍", "Grappling Hook": "抓钩", "Rope": "绳索", "Cable": "缆绳",
    "Rescue Hook": "救援钩", "Liquid Gun": "液体枪", "Sinking Potion": "沉陷药水",
    "Fertilizer": "肥料", "Mud Ball": "泥球", "Empty Honeycomb": "空蜂巢",
    "Raw Larva": "生幼虫", "Cooked Larva": "熟幼虫", "Cranberry": "蔓越莓",
    "Plain Donut": "原味甜甜圈", "Chocolate Donut": "巧克力甜甜圈", "Honey Donut": "蜂蜜甜甜圈",
    "Cranberry Donut": "蔓越莓甜甜圈", "Meat Donut": "肉馅甜甜圈", "Filter": "过滤芯",
    "Muddy Blob": "泥沼怪", "Sandy Blob": "流沙怪", "Tar Slime": "焦油史莱姆",
    "Vore Slime": "吞噬史莱姆", "Bee": "蜜蜂", "Tentacles": "触手", "Sinking": "沉陷",
    "Increases sink speed in quicksand": "加快在流沙中的下陷速度",
    "Bee hurts": "蜜蜂受伤", "Bee buzzes": "蜜蜂嗡嗡叫",
    "Thinnish mud": "浅泥潭", "Deep mud": "深泥潭", "Bottomless mud": "无底泥潭",
    "Dry Quicksand": "干流沙", "Soft Quicksand": "软流沙", "Mineral Clay": "矿物黏土",
    "Liquid Mire": "液态泥潭", "Sinky Liquid": "沉陷液", "Sinking Slime": "沉陷黏液",
    "Hardened Clay": "硬化黏土", "Liquid Chocolate": "液态巧克力", "Silt Sludge": "淤泥",
    "Honeycomb Empty": "空蜂巢", "Honeycomb Filled": "装满蜂蜜的蜂巢", "Sinking Rug": "沉陷地毯",
    "Flesh": "血肉", "Meat Wall Bottom": "血肉墙底部", "Meat Wall Conner": "血肉墙转角",
    "Meat Wall Side": "血肉墙侧面", "Meat Wall Gland": "血肉腺体", "Temp Meat": "血肉转化块",
    "waterlily": "睡莲", "Bog Grass": "泥沼草", "Cranberry Grass": "蔓越莓草丛",
    "Tendrils": "卷须", "Dead Leaves Pile": "枯叶堆", "Sand": "沙", "MucusFluid": "黏液",
    "Slime": "史莱姆黏液", "Bucket of Liquid Bog": "泥沼桶", "Bucket of Brown Clay": "褐色黏土桶",
    "Bucket of Mineral Clay": "矿物黏土桶", "Error bucket": "未知介质桶", "Bucket of Quicksand": "流沙桶",
    "Bucket of Sand": "干流沙桶", "Bucket of Mire": "液态泥潭桶", "Bucket of Slime": "沉陷黏液桶",
    "Bucket of Mucus": "黏液桶", "Bucket of Tar": "焦油桶", "Bucket of Acid": "酸液桶",
    "Bucket of Chocolate": "巧克力桶", "Bucket of Chocolate Powder": "巧克力粉桶",
    "Bucket of Slurry": "泥浆桶", "Bucket of Honey": "蜂蜜桶", "Rescuing": "救援绳",
    "Coil": "绳线轴", "Hook": "挂钩", "Grappling Hook Broken": "损坏的抓钩",
    "Larva Raw": "生幼虫", "Larva Cooked": "熟幼虫", "Filled Honeycomb": "装满蜂蜜的蜂巢",
    "Donut": "原味甜甜圈", "Glazed Donut": "糖霜甜甜圈", "Glazed Donut With Sprinkles": "彩糖糖霜甜甜圈",
    "Pink Donut With Sprinkles": "彩糖粉色甜甜圈", "Bottle of Mire": "瓶装泥浆",
    "Hot Chocolate": "热巧克力", "Error Potion": "未知药水", "Throwable Sinking Potion": "喷溅型沉陷药水",
    "Some viscous and sticky substance": "黏稠的沉陷药剂", "Some viscous and sticky substance now can be thrown": "可投掷的黏稠沉陷药剂",
    "Warm and sweet treat in a glass": "一杯温暖香甜的饮品", "Tall Leather Boots": "高筒皮靴",
    "Slimy Tall Leather Boots": "覆有黏液的高筒皮靴", "Mired": "深陷泥潭", "Empty": "未装填",
    "Maybe Water": "未知液体", "Funny toy which able to store and spit": "可储存并喷射介质的液体枪",
    'any "liquid" you could find in the world': "可装填世界中的多种流体与沉陷介质",
    "Cant be used in Creative": "仅限生存模式手持使用", "Can be attached to any solid material": "可挂接在坚固的支撑物上",
    "excluding sand and foliage": "不支持沙子与树叶", "Controls": "操作说明", "RMB": "鼠标右键",
    "shoot the hook": "发射抓钩", "Hold right click": "按住鼠标右键", "reel in while holding the tool": "手持工具时收绳",
    "Sneak + right click": "潜行并按住鼠标右键", "pay out; X disconnects": "放绳；按 X 断开连接",
    "The Hook is broken": "抓钩已损坏", "Can be fixed": "可以修复", "Gives you buoyancy in water": "在水中提供浮力",
    "prevents you from sinking": "帮助抵抗下陷", "Works in some forms of quicksand": "也适用于部分流沙和泥潭",
    "Hold Crouch button": "按住潜行键", "for sinking": "暂时关闭浮力以向下潜入",
    "Can be use as walking stick for testing": "可用作探测杖", "the ground in front of you": "探测前方地面与介质深度",
    "Also gives you much more stable footing that": "持续撑住长棍可获得更稳定的支撑",
    "increases your chance for surviving quicksand": "帮助在流沙中挣扎脱困", "RMB CLK": "单击鼠标右键",
    "Test ground": "探测地面", "RMB HOLD": "按住鼠标右键", "Increase chance for successful struggling": "撑住长棍辅助脱困",
    "Cant be used with Creative": "仅限生存模式手持使用", "Can be attached around solid columns": "可挂接在坚固的柱子",
    "and edges, or into the leaves": "边缘或树叶上", "throw the rope": "投出绳索",
    "It's melting in your hands": "握在手中会逐渐融化", "Twice better than Bone Meal": "效果约为骨粉的两倍",
    "Basic protection for your breathing": "为呼吸提供基础防护", "Mud Tentacles": "泥潭触手",
    "Bubble": "气泡", "Tar Treads": "焦油附着", "Slime Hole": "黏液陷坑", "Rescue": "救援连接",
    "Liquid Ball": "介质弹", "Depth: %s blocks": "深度：%s 格", "Reel in": "收绳（需手持）",
    "Pay out cable": "放绳（需手持）", "Release connector": "断开连接（需手持）", "MFQM Controls": "更多趣味流沙操作",
    "Vore Slime Spawn Egg": "吞噬史莱姆刷怪蛋", "Muddy Blob Spawn Egg": "泥沼怪刷怪蛋",
    "Sandy Blob Spawn Egg": "流沙怪刷怪蛋", "Tar Slime Spawn Egg": "焦油史莱姆刷怪蛋", "Bee Spawn Egg": "蜜蜂刷怪蛋",
    "Glue": "胶水", "Glue Bucket": "胶水桶", "Glue Scraper": "除胶铲", "Sticky Board": "粘鼠板", "Struggle": "挣扎",
    "Coated Sticky Board": "粘鼠板（已涂胶）", "Empty Sticky Board Base": "粘鼠板底板（未涂胶）",
    "Glue coating: %s/7. Place on solid ground to trap targets.": "胶层：%s/7；放在坚固地面上即可困住目标。",
    "No glue: this base cannot trap targets. Apply a glue bucket.": "尚未涂胶，不能困住目标；用胶水桶右键补胶。",
    "Struggling weakens bonds but deepens sinking. Rest to hold your depth.": "挣扎会削弱黏连，也会加深下陷；停止挣扎可保持深度。",
    "Reusable base. Coat with a glue bucket; repeated struggle wears out the glue.": "底板可回收重复使用；用胶水桶补胶，挣扎会消耗涂层。",
}

DEATHS = {
    "quicksand_suffocation": "%1$s 在沉陷介质中窒息了", "tar_burn": "%1$s 被滚烫的焦油灼伤了",
    "gas_asphyxiation": "%1$s 在毒气中窒息了", "acid_dissolve": "%1$s 被酸液溶解了",
    "flesh_consumption": "%1$s 被血肉吞噬了",
}

SOUND_SUBTITLES = {
    "sound.mfqm.mob.bee.hurt": "蜜蜂受伤",
    "sound.mfqm.mob.bee.say": "蜜蜂嗡嗡叫",
    "sound.mfqm.glue.enter": "胶水：黏住",
    "sound.mfqm.glue.wade": "胶水：蹚行",
    "sound.mfqm.glue.struggle": "胶水：挣扎",
    "sound.mfqm.glue.stretch": "胶水：黏丝拉伸",
    "sound.mfqm.glue.snap": "胶水：黏丝崩断",
    "sound.mfqm.glue.pour": "胶水：倾倒",
    "sound.mfqm.glue.scoop": "胶水：舀取",
    "sound.mfqm.glue.boot_stuck": "胶水：靴子黏留",
    "sound.mfqm.glue.boot_recover": "胶水：取回靴子",
    "sound.mfqm.glue.sole_step": "胶水：鞋底黏响",
    "sound.mfqm.glue.scrape": "胶水：刮除",
    "sound.mfqm.sticky_board.place": "粘鼠板：放置",
    "sound.mfqm.sticky_board.break": "粘鼠板：破坏",
    "sound.mfqm.sticky_board.step": "粘鼠板：踩踏",
    "sound.mfqm.sticky_board.reveal": "粘鼠板：弹现",
    "sound.mfqm.sticky_board.struggle": "粘鼠板：挣扎",
    "sound.mfqm.sticky_board.release": "粘鼠板：挣脱",
    "sound.mfqm.sticky_board.coat": "粘鼠板：涂胶",
    "sound.mfqm.struggle.mud": "泥潭：挣扎",
    "sound.mfqm.struggle.sand": "流沙：挣扎",
    "sound.mfqm.struggle.resin": "粘脂：挣扎",
    "sound.mfqm.struggle.web": "蛛网：挣扎",
    "sound.mfqm.struggle.liquid": "液态介质：挣扎",
}

CONFIG = {
    # Adhesive & glue
    "adhesiveBonds": "启用黏丝束缚",
    "creativeGroundPhysics": "创造模式地面受困",
    "glueBondDistance": "胶水黏丝断裂距离",
    "honeyBondDistance": "蜂蜜黏丝断裂距离",
    "tarBondDistance": "焦油黏丝断裂距离",
    "slimeBondDistance": "黏液黏丝断裂距离",
    "mudBondDistance": "泥潭黏丝断裂距离",
    "bootLossChance": "拔脚留靴概率",
    "glueActivityRadius": "胶水受困活动半径",
    "honeyActivityRadius": "蜂蜜受困活动半径",
    "tarActivityRadius": "焦油受困活动半径",
    "slimeActivityRadius": "黏液受困活动半径",
    "mudActivityRadius": "泥潭受困活动半径",
    "boardActivityRadius": "粘鼠板受困活动半径",
    "glueVerticalDistance": "胶水黏丝竖向断裂距离",
    "honeyVerticalDistance": "蜂蜜黏丝竖向断裂距离",
    "tarVerticalDistance": "焦油黏丝竖向断裂距离",
    "slimeVerticalDistance": "黏液黏丝竖向断裂距离",
    "boardVerticalDistance": "粘鼠板黏丝竖向断裂距离",
    "glueViscosityMultiplier": "胶水黏度倍率",
    "boardViscosityMultiplier": "粘鼠板黏度倍率",
    "tarViscosityMultiplier": "焦油黏度倍率",
    "honeyViscosityMultiplier": "蜂蜜黏度倍率",
    "slimeViscosityMultiplier": "黏液黏度倍率",
    "glueHookResistanceMultiplier": "胶水钩索阻力倍率",
    "boardHookResistanceMultiplier": "粘鼠板钩索阻力倍率",
    "tarHookResistanceMultiplier": "焦油钩索阻力倍率",
    "honeyHookResistanceMultiplier": "蜂蜜钩索阻力倍率",
    "slimeHookResistanceMultiplier": "黏液钩索阻力倍率",
    "residualStickyDrag": "启用残胶鞋底阻尼",
    "residualDragMultiplier": "残胶阻尼倍率",
    "residualJumpReduction": "启用鞋底残胶跳跃受限",
    "residualJumpMultiplier": "鞋底残胶跳跃受限倍率",
    "glueResidualDragMultiplier": "胶水鞋底残胶倍率",
    "boardResidualDragMultiplier": "粘鼠板鞋底残胶倍率",
    "tarResidualDragMultiplier": "焦油鞋底残胶倍率",
    "honeyResidualDragMultiplier": "蜂蜜鞋底残胶倍率",
    "slimeResidualDragMultiplier": "黏液鞋底残胶倍率",
    "persistentSoleResidue": "鞋底残胶持久保留（仅水洗清除）",
    "genGluePools": "生成胶水池",
    "genStickyBoards": "遗迹生成粘鼠板",
    "genJungleTempleStickyBoards": "丛林神庙生成粘鼠板",
    "genDesertPyramidStickyBoards": "沙漠神殿生成粘鼠板",
    "genStrongholdStickyBoards": "要塞生成粘鼠板",
    "genMineshaftDungeonStickyBoards": "矿井与地牢生成粘鼠板",
    "jungleTempleStickyBoardChance": "丛林神庙粘鼠板生成概率（%）",
    "jungleTempleStickyBoardMin": "丛林神庙粘鼠板最少数量",
    "jungleTempleStickyBoardMax": "丛林神庙粘鼠板最多数量",
    "desertPyramidStickyBoardChance": "沙漠神殿粘鼠板生成概率（%）",
    "desertPyramidStickyBoardMin": "沙漠神殿粘鼠板最少数量",
    "desertPyramidStickyBoardMax": "沙漠神殿粘鼠板最多数量",
    "strongholdStickyBoardChance": "要塞粘鼠板生成概率（%）",
    "strongholdStickyBoardMin": "要塞粘鼠板最少数量",
    "strongholdStickyBoardMax": "要塞粘鼠板最多数量",
    "mineshaftStickyBoardChance": "矿井粘鼠板生成概率（%）",
    "mineshaftStickyBoardMin": "矿井粘鼠板最少数量",
    "mineshaftStickyBoardMax": "矿井粘鼠板最多数量",
    "dungeonStickyBoardChance": "地牢粘鼠板生成概率（%）",
    "dungeonStickyBoardMin": "地牢粘鼠板最少数量",
    "dungeonStickyBoardMax": "地牢粘鼠板最多数量",
    "concealedStickyBoardChance": "遗迹隐形粘鼠板生成比例（%）",
    "gluePoolChance": "胶水池候选间隔",
    "gluePoolShallowDepth": "浅胶水池深度",
    "gluePoolMinDeepDepth": "深胶水池最小深度",
    "gluePoolMaxDeepDepth": "深胶水池最大深度",
    # Worldgen
    "genMud": "生成泥潭",
    "genMire": "生成黏稠泥潭",
    "genDeepMud": "生成深泥潭",
    "genLiquidMire": "生成液态泥潭",
    "genMoor": "生成泥沼转化地形",
    "genBog": "生成泥沼",
    "genMorass": "生成泥泽",
    "genQuicksand": "生成流沙",
    "genSoftQuicksand": "生成软流沙",
    "genSoftQuicksandForest": "森林生成软流沙",
    "genJungleQuicksand": "生成丛林流沙",
    "genSinkingSand": "生成干流沙",
    "genSoftSnow": "生成松软积雪",
    "genHardenedClay": "生成硬化黏土",
    "genHardenedClayPath": "生成硬化黏土小径",
    "genSinkingClay": "生成沉陷黏土",
    "genLarvae": "生成幼虫坑",
    "genWeb": "生成浓密蛛网",
    "genWebSpawner": "蛛网生成刷怪笼",
    "genTar": "生成焦油池",
    "genSlime": "生成沉陷黏液池",
    "genCorruptedSand": "生成腐化沙",
    "genMeat": "生成血肉深坑",
    "genMeatSwallow": "生成吞噬血肉",
    "genWastePit": "生成泥浆废物坑",
    "genMucusBlossom": "生成黏液花",
    "genMoss": "生成缠根苔藓",
    "genBrownClay": "生成褐色黏土",
    "genMineralClay": "生成矿物黏土",
    "genWax": "生成蜂蜡地形",
    "genBeeHive": "生成蜂巢",
    "genNetherHoney": "下界生成蜂蜜",
    "genGravelPit": "生成砂砾坑",
    "genDesertTombs": "生成沙漠墓",
    "genNetherWastePit": "下界生成废物坑",
    "genTempleQuicksand": "神殿生成流沙陷阱",
    "genMarshReforming": "启用湿地地形改造",
    "customSwampWaterColor": "使用自定义沼泽水色",
    "altitudeShift": "生成高度偏移",
    "quicksandGenMultiplier": "自然流沙生成频率倍率",
    "webNestGenMultiplier": "浓密蛛网巢生成频率倍率",
    # Mobs
    "enableCustomSlimes": "启用模组黏液生物",
    "spawnVoreSlime": "生成吞噬史莱姆",
    "spawnMuddyBlob": "生成泥沼怪",
    "spawnSandBlob": "生成流沙怪",
    "spawnTarSlime": "生成焦油史莱姆",
    # Items
    "enableWadingBoots": "启用涉水靴配方",
    "enableLongStick": "启用长棍配方",
    "enableRope": "启用绳索配方",
    "enableGrapplingHook": "启用抓钩配方",
    "enableLifeJacket": "启用救生衣配方",
    "enableGasMask": "启用防毒面具配方",
    "enableSinkingPotion": "启用沉陷药水配方",
    "enableLiqGun": "启用液体枪配方",
    # Options
    "hotTar": "焦油造成热伤害",
    "tentaclesInFlesh": "血肉坑生成触手",
    "mudTentacles": "泥潭生成触手",
    "gasSlurry": "泥浆毒气效果",
    "bubblesOnSurface": "介质表面生成气泡",
    "tarTreads": "启用焦油黏连",
    "hookAsRider": "抓钩附着生物",
    "enableHandRescue": "启用空手救援",
    "realisticSuffocation": "玩家使用缓冲空气量",
    "realisticMobSuffocation": "生物使用缓冲空气量",
    "realisticBoots": "计算靴子负重",
    "realisticArmor": "计算盔甲负重",
    "weightCalc": "计算背包负重",
    "damageMultiplier": "模组伤害倍率",
    # Client controls, HUD & rendering
    "enableStruggleKey": "启用专用挣扎键",
    "forceFirstPerson": "深陷时强制第一人称",
    "coverPlayerWithMud": "显示玩家介质覆盖层",
    "customAirHud": "显示沉陷空气量",
    "struggleHint": "显示受困挣扎提示",
    "ysmCompatibility": "YSM 模型兼容",
    "ysmCoating": "YSM 高度覆膜（实验）",
    "ysmStruggleAnimation": "YSM 挣扎动作",
    "playerAnimatorCompatibility": "PlayerAnimator 动画兼容",
    "quicksandOpacity": "深陷时遮挡第一人称视野",
    "bubbleEffects": "显示表面气泡",
    "tarTreadsEffect": "显示焦油附着效果",
    "struggleAnimation": "显示挣扎动作",
    "struggleCamera": "挣扎时镜头轻微起伏",
    "adhesiveTethers": "显示腿脚黏膜与拉丝",
    "stickyFootprints": "显示残胶脚印",
    "glueCoating3d": "贴肤薄膜细节（全部材质）",
    "coatingOpacity": "全局覆盖透明强度",
    "coatingThickness": "全局胶层微起伏",
    "strandDisplayLimit": "每个角色黏丝束显示上限",
    "strandDensity": "每个接触的独立黏丝数量",
    "materialOpacity": "此材质覆盖透明强度",
    "materialThickness": "此材质胶层微起伏",
    "materialStrands": "此材质黏丝束显示上限",
    # Common compat
    "biomesOPlenty": "超多生物群系兼容生成",
    "defaultWorld": "原版世界生成",
    "twilightForest": "暮色森林兼容生成",
    "betweenlands": "交错次元兼容生成",
    "abyssalcraft": "深渊国度兼容生成",
    "wildycraft": "荒野模组兼容生成",
    "adventOfAscension": "虚无世界兼容生成",
    "extraUtilities": "额外实用设备兼容生成",
    "forceCustomWorldGen": "强制自定义世界生成",
}

CONFIG_ENUMS = {
    "mfqm.configuration.ysmCompatibility.AUTO": "自动",
    "mfqm.configuration.ysmCompatibility.FORCE": "强制",
    "mfqm.configuration.ysmCompatibility.OFF": "关闭",
}

CONFIG_TOOLTIPS = {
    "enableStruggleKey": "仅影响本机。默认开启，可在按键设置中自由改绑为任意键盘或鼠标按键；若与副手切换共用同一按键，仅在受困时优先响应挣扎。关闭后隐藏该按键项。",
    "struggleHint": "仅影响本机。陷入流沙、胶水、蛛网或粘鼠板时，在屏幕下方显示包含当前已绑定挣扎键位的轻量化提示语。",
    "creativeGroundPhysics": "开启后，关闭飞行的创造玩家也会黏住、下陷并需要挣扎。飞行和旁观始终免疫；创造模式仍免受伤害。",
    "glueCoating3d": "将胶水、焦油、蜂蜜、黏液及泥沙等残留显示为贴合实际皮肤和衣物的薄膜，沿用 3D Skin Layers 的凹凸表面。关闭后取消微起伏，仍保留贴肤覆盖，不影响黏力和水洗。",
    "gluePoolChance": "适宜新区块平均每此数量尝试一个胶水池候选；值越小，候选越多，地形不适宜时仍不会生成。",
    "bootLossChance": "胶水或涂胶粘鼠板中奋力拔脚、挣断时的单次留靴概率。每次连续受困只检查一次；靴子的原有组件完整保留。",
    "realisticSuffocation": "开启时玩家耗尽沉陷空气量后才受窒息伤害；关闭时头部没入危险介质便可能受伤。",
    "realisticMobSuffocation": "开启时生物耗尽沉陷空气量后才受窒息伤害；关闭时头部没入危险介质便可能受伤。",
    "hookAsRider": "允许抓钩辅助实体附着在普通生物上，不会让玩家骑乘该生物。",
    "concealedStickyBoardChance": "遗迹与结构中自然生成的粘鼠板以隐形状态生成的百分比概率（0～100，默认 30）。仅影响新区块。",
    "glueViscosityMultiplier": "调节胶水的黏度与拖拽强度，范围 0.1～10.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "boardViscosityMultiplier": "调节涂胶粘鼠板的黏度与拖拽强度，范围 0.1～10.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "tarViscosityMultiplier": "调节焦油的黏度与拖拽强度，范围 0.1～10.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "honeyViscosityMultiplier": "调节蜂蜜的黏度与拖拽强度，范围 0.1～10.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "slimeViscosityMultiplier": "调节沉陷黏液与黏液的黏度与拖拽强度，范围 0.1～10.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "glueHookResistanceMultiplier": "调节抓钩与绳索从胶水中拉脱的阻力倍率；设为 0 时禁止用抓钩或绳索脱困。",
    "boardHookResistanceMultiplier": "调节抓钩与绳索从粘鼠板上拉脱的阻力倍率；设为 0 时禁止用抓钩或绳索脱困。",
    "tarHookResistanceMultiplier": "调节抓钩与绳索从焦油中拉脱的阻力倍率；设为 0 时禁止用抓钩或绳索脱困。",
    "honeyHookResistanceMultiplier": "调节抓钩与绳索从蜂蜜中拉脱的阻力倍率；设为 0 时禁止用抓钩或绳索脱困。",
    "slimeHookResistanceMultiplier": "调节抓钩与绳索从沉陷黏液中拉脱的阻力倍率；设为 0 时禁止用抓钩或绳索脱困。",
    "residualStickyDrag": "离开黏性介质后，脚底残留胶质会在地面行走时产生物理阻尼，可通过走动磨掉或涉水洗净。服务器设置由服务器决定，并同步至客户端。",
    "residualDragMultiplier": "调节离开黏性介质后鞋底残胶造成的地面行走阻尼倍率，范围 0.0～2.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "residualJumpReduction": "鞋底带有黏性残胶时压低起跳高度；胶水与粘鼠板惩罚重于蜂蜜与黏液。服务器设置由服务器决定，并同步至客户端。",
    "residualJumpMultiplier": "调节鞋底残胶造成的起跳高度削减倍率，范围 0.0～2.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "glueResidualDragMultiplier": "单独调节胶水鞋底残胶的行走阻尼与跳跃受限倍率，范围 0.0～3.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "boardResidualDragMultiplier": "单独调节粘鼠板鞋底残胶的行走阻尼与跳跃受限倍率，范围 0.0～3.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "tarResidualDragMultiplier": "单独调节焦油鞋底残胶的行走阻尼与跳跃受限倍率，范围 0.0～3.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "honeyResidualDragMultiplier": "单独调节蜂蜜鞋底残胶的行走阻尼与跳跃受限倍率，范围 0.0～3.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "slimeResidualDragMultiplier": "单独调节沉陷黏液与黏液鞋底残胶的行走阻尼与跳跃受限倍率，范围 0.0～3.0（默认 1.0）。服务器设置由服务器决定，并同步至客户端。",
    "persistentSoleResidue": "开启后，鞋底残留胶质、物理阻尼、脚印与鞋底涂覆不会随走动或时间自然脱落，需涉水或淋雨洗净；关闭后可随走动自然磨掉。服务器设置由服务器决定。",
    "genMineshaftDungeonStickyBoards": "废弃矿井与刷怪笼地牢生成粘鼠板。服务器设置由服务器决定；世界生成设置仅影响新区块。",
    "jungleTempleStickyBoardChance": "丛林神庙生成粘鼠板的百分比概率（0～100，默认 100）。仅影响新区块。",
    "jungleTempleStickyBoardMin": "丛林神庙触发生成时的最少粘鼠板数量（默认 2）。仅影响新区块。",
    "jungleTempleStickyBoardMax": "丛林神庙触发生成时的最多粘鼠板数量（默认 4）。仅影响新区块。",
    "desertPyramidStickyBoardChance": "沙漠神殿生成粘鼠板的百分比概率（0～100，默认 100）。仅影响新区块。",
    "desertPyramidStickyBoardMin": "沙漠神殿触发生成时的最少粘鼠板数量（默认 2）。仅影响新区块。",
    "desertPyramidStickyBoardMax": "沙漠神殿触发生成时的最多粘鼠板数量（默认 4）。仅影响新区块。",
    "strongholdStickyBoardChance": "要塞生成粘鼠板的百分比概率（0～100，默认 100）。仅影响新区块。",
    "strongholdStickyBoardMin": "要塞触发生成时的最少粘鼠板数量（默认 8）。仅影响新区块。",
    "strongholdStickyBoardMax": "要塞触发生成时的最多粘鼠板数量（默认 16）。仅影响新区块。",
    "mineshaftStickyBoardChance": "废弃矿井生成粘鼠板的百分比概率（0～100，默认 80）。仅影响新区块。",
    "mineshaftStickyBoardMin": "废弃矿井触发生成时的最少粘鼠板数量（默认 3）。仅影响新区块。",
    "mineshaftStickyBoardMax": "废弃矿井触发生成时的最多粘鼠板数量（默认 7）。仅影响新区块。",
    "dungeonStickyBoardChance": "刷怪笼地牢生成粘鼠板的百分比概率（0～100，默认 40）。仅影响新区块。",
    "dungeonStickyBoardMin": "刷怪笼地牢触发生成时的最少粘鼠板数量（默认 1）。仅影响新区块。",
    "dungeonStickyBoardMax": "刷怪笼地牢触发生成时的最多粘鼠板数量（默认 2）。仅影响新区块。",
    "quicksandGenMultiplier": "控制自然流沙、泥沼与陷阱坑的整体生成频率倍率（0.0～4.0，默认 0.45；0 为关闭）。仅影响新区块。",
    "webNestGenMultiplier": "控制森林与丛林中浓密蛛网巢的生成频率倍率（0.0～4.0，默认 0.25；0 为关闭）。仅影响新区块。",
    "forceFirstPerson": "仅影响本机显示。眼睛没入沉陷介质时自动切换为第一人称视角，不影响物理。",
    "coverPlayerWithMud": "仅影响本机显示。在玩家模型上渲染泥浆、胶水等沉陷介质覆盖层，不影响物理。",
    "customAirHud": "仅影响本机显示。没入沉陷介质时显示自定义沉陷空气量指示条，不影响物理。",
    "quicksandOpacity": "仅影响本机显示。眼睛没入沉陷介质时在第一人称屏幕叠加遮挡视野的介质覆层，不影响物理。",
    "bubbleEffects": "仅影响本机显示。在沉陷介质表面渲染冒泡视觉效果，不影响物理。",
    "tarTreadsEffect": "仅影响本机显示。为受焦油影响的目标渲染焦油附着与拉丝视觉效果，不影响物理。",
    "adhesiveTethers": "仅影响本机显示。为受困目标与沾胶脚步渲染腿脚黏膜与拉丝效果，不影响物理。",
    "ysmCompatibility": "自动按玩家识别 YSM 2.6.5。强制模式为所有玩家停用原版覆膜和挣扎姿势。关闭后保留原版渲染流程。",
    "ysmCoating": "泥浆和胶水按接触高度覆盖 YSM 模型，离池后随动作保留。遇到光影或透明材质异常时可单独关闭，拉丝仍然保留。",
    "ysmStruggleAnimation": "仅影响本机显示。为受支持的 YSM 2.6.5 模型施加受困与挣扎身体晃动。若与模型自带动作冲突可单独关闭，不影响物理。",
    "playerAnimatorCompatibility": "仅影响本机显示。安装 PlayerAnimator 模组时启用内置的关键帧受困与挣扎动画；关闭后改用模组自带的程序化动作，不影响物理。",
    "struggleAnimation": "仅影响本机显示。为受困的玩家和生物渲染身体、四肢及第一人称手部的受困与挣扎动作，不影响物理。",
    "struggleCamera": "仅影响本机显示。挣扎动作生效时施加轻微的镜头起伏与倾斜。关闭后保持视角完全稳定，不影响物理。",
    "stickyFootprints": "仅影响本机显示。脚底沾有黏性或泥沙残留时，在地面行走留下对应颜色的贴地脚印。",
    "strandDensity": "每个接触的黏丝基数，默认 8，范围 1～128；每个角色满额最多约 512 根，上限可调至 8192 根。接触少时每组最多增密四倍，但不超出总预算；移动后接触逐渐增加。位置、宽厚和轻微弯曲稳定随机，根部始终在介质内且不分叉。高数值会增加绘制开销，不改变物理黏力。",
}

FORGE_CONFIG_UI = {
    "mfqm.configuration.forge.remote_server": "只有远程服务器能修改这些设置。",
    "mfqm.configuration.forge.local_world_required": "请打开本地世界以编辑其服务器设置。",
    "mfqm.configuration.forge.not_loaded": "Forge 尚未加载此配置。",
    "mfqm.configuration.forge.context_changed": "配置已卸载。请重新打开此页面后编辑。",
    "mfqm.configuration.forge.save_failed": "保存失败。请重试或查看游戏日志。",
    "mfqm.configuration.forge.saving": "正在保存世界设置……",
    "mfqm.configuration.forge.invalid_number": "请修正高亮显示的数值后再保存。",
    "mfqm.configuration.forge.range": "允许范围：%1$s ～ %2$s（含端点）",
}


def _strip_java_comments(source: str) -> str:
    return _JAVA_TOKEN_RE.sub(
        lambda match: " " if match.group(0).startswith(("//", "/*", '"""')) else match.group(0),
        source,
    )


def _extract_enum_keys(clean_source: str) -> set[str]:
    enum_source = _JAVA_TOKEN_RE.sub(" ", clean_source)
    enum_decls: dict[str, list[str]] = {}
    for enum_name, enum_body in _ENUM_DECL_RE.findall(enum_source):
        header = enum_body.split(";", 1)[0]
        enum_decls[enum_name] = [
            match.group(1)
            for entry in header.split(",")
            if (match := re.match(r"\s*([A-Za-z_]\w*)", entry))
        ]
    keys: set[str] = set()
    for key, enum_name in _DEFINE_ENUM_RE.findall(clean_source):
        for const in enum_decls.get(enum_name, ()):
            keys.add(f"mfqm.configuration.{key}.{const}")
    return keys


def build():
    english = json.loads((LANG / "en_us.json").read_text(encoding="utf-8"))
    previous = json.loads((LANG / "zh_cn.json").read_text(encoding="utf-8"))
    result = {}
    for key, value in english.items():
        if key.startswith("death.attack."):
            cause = key.split(".")[2]
            result[key] = DEATHS[cause] if key.count(".") == 2 else (
                "%1$s 在逃离%2$s时" + DEATHS[cause].replace("%1$s ", "") if key.endswith(".player") else
                "%1$s 在逃离手持%3$s的%2$s时" + DEATHS[cause].replace("%1$s ", ""))
        elif key in previous:
            result[key] = previous[key]
        elif key in SOUND_SUBTITLES:
            result[key] = SOUND_SUBTITLES[key]
        elif key in CONFIG_ENUMS:
            result[key] = CONFIG_ENUMS[key]
        elif key in FORGE_CONFIG_UI:
            result[key] = FORGE_CONFIG_UI[key]
        elif key.startswith("mfqm.configuration."):
            continue  # Explicit translations populated below.
        elif key in ("container.mfqm.honey_chest", "tooltip.mfqm.life_jacket", "tooltip.mfqm.wading_boots"):
            continue  # Explicit translations below.
        else:
            result[key] = WORDS[value]  # Fail explicitly on a newly introduced untranslated value.

    result.update(previous)
    result.update(SOUND_SUBTITLES)
    result.update(CONFIG_ENUMS)
    result.update(FORGE_CONFIG_UI)
    result.update({
        "itemGroup.mfqm": "更多趣味流沙",
        "key.categories.mfqm.controls": "更多趣味流沙操作",
        "entity.mfqm.adhesive_tether": "黏丝连接",
        "entity.mfqm.stuck_boots": "留存靴子",
        "entity.mfqm.rope": "绳索连接",
        "entity.mfqm.hook": "抓钩连接",
        "entity.mfqm.rescue": "救援连接",
        "entity.mfqm.sinking_potion": "喷溅型沉陷药水",
        "container.mfqm.honey_chest": "蜂蜜宝箱",
    })

    for key, label in CONFIG.items():
        result["mfqm.configuration." + key] = label
        result["mfqm.configuration." + key + ".tooltip"] = CONFIG_TOOLTIPS.get(
            key, label + "。服务器设置由服务器决定；世界生成设置仅影响新区块。"
        )

    result.update({
        "mfqm.configuration.title": "更多趣味流沙设置",
        **{
            "mfqm.configuration." + k: v
            for k, v in {
                "adhesive": "黏连与胶水",
                "worldgen": "世界生成",
                "mobs": "生物生成",
                "items": "工具获取",
                "options": "玩法与物理",
                "hud": "界面与视角",
                "rendering": "画面显示",
                "compat": "模组兼容",
                "controls": "操作设置",
            }.items()
        },
        "tooltip.mfqm.life_jacket": "在支持的沉陷介质中提供浮力；潜行时关闭，胶水中无效。",
        "tooltip.mfqm.wading_boots": "支撑浅层部分沉陷介质；深处、胶水及涂胶板中无效。胶水中拔脚可能留下靴子。",
        "itemGrapplingHook.instruction3": "不能挂在沙子、砂砾或树叶上",
        "itemGrapplingHook.instruction10": "放绳；默认 X 断开",
        "itemRope.instruction10": "放绳；默认 X 断开",
        "item.mfqm.sand_bucket": "沙子桶",
        "item.BucketOfSand.name": "沙子桶",
        "item.mfqm.quicksand_bucket": "丛林流沙桶",
        "item.BucketOfQuicksand.name": "丛林流沙桶",
    })

    for kind, label in (("server", "服务器玩法"), ("common", "通用设置"), ("client", "客户端设置")):
        prefix = "mfqm.configuration.section.mfqm." + kind + ".toml"
        result[prefix] = label
        result[prefix + ".title"] = label
    for medium in ("glue", "honey", "tar", "slime", "mud", "board"):
        result["mfqm.configuration." + medium + "ActivityRadius.tooltip"] = (
            "完整黏力时可实际走动的半径，单位为格。挣扎会扩大范围；黏丝接近边缘才回拉。断裂距离至少保留半径加 0.4 格，供转身和短跳。"
        )
    for family, label in (
        ("glue", "胶水与涂胶板"),
        ("tar", "焦油"),
        ("honey", "蜂蜜与蜂蜡"),
        ("slime", "黏液与其他软质残留"),
        ("mud", "泥沙与其他残留"),
    ):
        result["mfqm.configuration." + family + "Visuals"] = label + "显示设置"
    for field in ("coatingOpacity", "materialOpacity"):
        result["mfqm.configuration." + field + ".tooltip"] = (
            "仅影响本机显示。1 为原始透明强度，0 隐藏覆盖；全局值与材质值相乘，不改变浸入高度、水洗或黏力。"
        )
    for field in ("coatingThickness", "materialThickness"):
        result["mfqm.configuration." + field + ".tooltip"] = (
            "仅影响本机显示。1 为默认薄胶层的细微起伏；全局值与材质值相乘，0 取消起伏。不会把整个身体撑成厚壳，不改变浸入高度和黏力。"
        )
    for field in ("strandDisplayLimit", "materialStrands"):
        result["mfqm.configuration." + field + ".tooltip"] = (
            "每个角色可见接触组数量，默认 64，范围 0～64；每组最多 128 根独立完整黏丝，由密度设置控制。取全局与材质上限中较小的值，优先显示脚边新连接；远处旧丝淡出，不影响服务器物理。"
        )
    for medium in ("glue", "honey", "tar", "slime", "board"):
        result["mfqm.configuration." + medium + "VerticalDistance.tooltip"] = (
            "黏丝竖向延伸超过此距离时断开，单位为格。与水平活动半径独立；延长不会使角色飞行。服务器决定此值。"
        )
    for key in ("mudBondDistance", "mudActivityRadius"):
        result["mfqm.configuration." + key + ".tooltip"] = (
            "保留的旧版配置项。泥潭等非黏性介质已不再生成黏丝，此项不再影响它们；下陷与挣扎仍生效。"
        )

    clean_source = _strip_java_comments(MOD_CONFIG.read_text(encoding="utf-8"))
    missing = set(_DEFINE_KEY_RE.findall(clean_source)) - CONFIG.keys()
    if missing:
        raise ValueError("Untranslated configuration: " + str(sorted(missing)))

    missing_enums = _extract_enum_keys(clean_source) - CONFIG_ENUMS.keys()
    if missing_enums:
        raise ValueError("Untranslated configuration enum options: " + str(sorted(missing_enums)))

    if SOUNDS_JSON.is_file():
        sounds_data = json.loads(SOUNDS_JSON.read_text(encoding="utf-8"))
        sound_subtitles = {
            definition["subtitle"]
            for definition in sounds_data.values()
            if isinstance(definition, dict) and isinstance(definition.get("subtitle"), str)
        }
        missing_subtitles = sound_subtitles - SOUND_SUBTITLES.keys()
        if missing_subtitles:
            raise ValueError("Untranslated sound subtitles: " + str(sorted(missing_subtitles)))

    (LANG / "zh_cn.json").write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Complete zh_cn:", len(english), "English keys covered;", len(result), "Chinese keys total")


if __name__ == "__main__":
    build()
