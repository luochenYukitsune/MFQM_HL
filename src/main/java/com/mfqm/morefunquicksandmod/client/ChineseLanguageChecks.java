package com.mfqm.morefunquicksandmod.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraftforge.common.ForgeConfigSpec;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Resource and actual language-manager checks in the isolated packaged client. */
final class ChineseLanguageChecks {
    static void run(Minecraft game) throws java.io.IOException {
        var container=net.minecraftforge.fml.ModList.get().getModContainerById(MFQM.MOD_ID).orElseThrow();
        var factory=container.getCustomExtension(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class).orElseThrow();
        var screen=factory.screenFunction().apply(game,game.screen);
        require(screen instanceof MfqmConfigScreen,"configuration screen factory");
        JsonObject english=read(game,"en_us"),chinese=read(game,"zh_cn"),russian=read(game,"ru_ru");
        int configRows=verifyConfigScreen(game,(MfqmConfigScreen) screen,english,chinese,russian);
        for(var entry:english.entrySet()) {
            require(chinese.has(entry.getKey()),"Chinese translation missing: "+entry.getKey());
            require(formats(entry.getValue().getAsString()).equals(formats(chinese.get(entry.getKey()).getAsString())),
                    "format arguments mismatch: "+entry.getKey());
        }
        for(var entry:chinese.entrySet()) {
            String text=entry.getValue().getAsString();
            require(text.codePoints().anyMatch(c -> c>=0x3400 && c<=0x9fff),"Chinese text missing: "+entry.getKey());
        }
        boolean active="zh_cn".equals(game.options.languageCode);
        if(active) {
            require(I18n.get("itemGroup.mfqm").equals(chinese.get("itemGroup.mfqm").getAsString()),"loaded Chinese creative tab");
            for(var item:BuiltInRegistries.ITEM)if(BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(MFQM.MOD_ID))
                require(chinese.has(item.getDescriptionId()),"registered item name: "+item.getDescriptionId());
            for(var type:BuiltInRegistries.ENTITY_TYPE)if(BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(MFQM.MOD_ID))
                require(chinese.has(type.getDescriptionId()),"registered entity name: "+type.getDescriptionId());
            require(!I18n.get("mfqm.configuration.creativeGroundPhysics").equals("mfqm.configuration.creativeGroundPhysics"),"loaded Chinese settings");
        }
        MFQM.LOGGER.info("MFQM_CHINESE_CHECKS_COMPLETE englishKeys={} chineseKeys={} active={} configScreen=true formats=true registeredNames=true configRows={}",
                english.size(),chinese.size(),active,configRows);
    }

    private static int verifyConfigScreen(Minecraft game, MfqmConfigScreen screen, JsonObject... languages) {
        int width=game.getWindow().getGuiScaledWidth(),height=game.getWindow().getGuiScaledHeight();
        screen.init(game,width,height);
        require(screen.children().stream().anyMatch(widget -> widget instanceof Button button
                && button.active && button.getMessage().equals(Component.translatable("controls.keybinds.title"))),
                "config menu exposes vanilla key bindings");
        int totalRows=0;
        var connection=game.getConnection();
        boolean local=connection!=null && connection.getConnection().isMemoryConnection()
                && game.getSingleplayerServer()!=null;
        for(var section:MfqmConfigScreen.Section.values()) {
            boolean expected=section.spec.isLoaded() && (section!=MfqmConfigScreen.Section.SERVER || local);
            Button entry=screen.sectionButton(section);
            require(entry.active==expected,"config availability: "+section);
            var editor=screen.openSection(section);
            if(!expected) {
                require(editor==null && entry.getTooltip()!=null,"disabled config explanation: "+section);
                continue;
            }
            require(editor!=null,"loaded config opens editor: "+section);
            editor.init(game,width,height);
            Button done=editor.children().stream()
                    .filter(widget -> widget instanceof Button button && button.getMessage().equals(CommonComponents.GUI_DONE))
                    .map(Button.class::cast).findFirst().orElseThrow();
            Map<List<String>,ForgeConfigSpec.ValueSpec> remaining=new LinkedHashMap<>();
            collectRules(section.spec.getSpec(),List.of(),remaining);
            for(var row:editor.settingRows()) {
                var setting=row.setting;
                var path=setting.path();
                require(remaining.remove(path)==setting.rules(),"unexpected, duplicate or wrong config spec row: "+path);
                checkConfigTranslation(setting.key(),languages);
                checkConfigTranslation(setting.key()+".tooltip",languages);
                for(int i=0;i<path.size()-1;i++) checkConfigTranslation("mfqm.configuration."+path.get(i),languages);
                Object saved=setting.value().get();
                if(setting.value() instanceof ForgeConfigSpec.BooleanValue) {
                    require(row.control instanceof Button && row.control.active,"boolean config widget: "+path);
                    ((Button) row.control).onPress();
                    require(Objects.equals(setting.value().get(),saved),"boolean edit stays staged: "+path);
                } else if (saved instanceof ModConfig.YsmMode mode) {
                    require(row.control instanceof Button && row.control.active, "YSM mode selector");
                    var button = (Button) row.control;
                    var modes = ModConfig.YsmMode.values();
                    for (int i = 1; i <= modes.length; i++) {
                        button.onPress();
                        String key = setting.key()+"."+modes[(mode.ordinal()+i)%modes.length].name();
                        checkConfigTranslation(key, languages);
                        require(button.getMessage().equals(Component.translatable(key))
                                && setting.value().get() == saved, "YSM mode cycles locally: "+key);
                    }
                } else {
                    var range=setting.rules().getRange();
                    require(row.control instanceof EditBox && range!=null,"numeric config widget and bounds: "+path);
                    var field=(EditBox) row.control;
                    require(Objects.equals(setting.parseNumber(range.getMin().toString()),range.getMin())
                            && Objects.equals(setting.parseNumber(range.getMax().toString()),range.getMax()),
                            "inclusive Forge range boundaries: "+path);
                    boolean integer=setting.value() instanceof ForgeConfigSpec.IntValue;
                    String below=integer ? Long.toString(((Number) range.getMin()).longValue()-1)
                            : Double.toString(((Number) range.getMin()).doubleValue()-1);
                    String above=integer ? Long.toString(((Number) range.getMax()).longValue()+1)
                            : Double.toString(((Number) range.getMax()).doubleValue()+1);
                    require(setting.parseNumber(below)==null && setting.parseNumber(above)==null
                            && setting.parseNumber("NaN")==null && setting.parseNumber("1e9999")==null
                            && (!integer || setting.parseNumber("1.0")==null),"invalid Forge numeric values: "+path);
                    field.setValue(above);
                    require(!done.active,"invalid edit disables saving: "+path);
                    field.setValue(range.getMin().toString());
                    require(done.active && Objects.equals(setting.value().get(),saved),"valid edit stays staged: "+path);
                }
                totalRows++;
            }
            require(remaining.isEmpty(),"missing config rows: "+section+" "+remaining.keySet());
        }
        return totalRows;
    }

    private static void collectRules(UnmodifiableConfig config,List<String> base,
                                     Map<List<String>,ForgeConfigSpec.ValueSpec> result) {
        for(var entry:config.entrySet()) {
            var path=new ArrayList<>(base);
            path.add(entry.getKey());
            if(entry.getRawValue() instanceof UnmodifiableConfig nested) collectRules(nested,path,result);
            else result.put(path,(ForgeConfigSpec.ValueSpec) entry.getRawValue());
        }
    }

    private static void checkConfigTranslation(String key,JsonObject... languages) {
        for(var language:languages) require(language.has(key),"missing configuration translation: "+key);
        for(var language:languages) require(formats(language.get(key).getAsString())
                .equals(formats(languages[0].get(key).getAsString())),"configuration translation format: "+key);
    }

    private static JsonObject read(Minecraft game,String locale) throws java.io.IOException {
        try(var reader=game.getResourceManager().getResource(MFQM.id("lang/"+locale+".json"))
                .orElseThrow().openAsReader()) {return JsonParser.parseReader(reader).getAsJsonObject();}
    }
    private static java.util.List<String> formats(String value) {
        var found=new java.util.ArrayList<String>();
        var matcher=java.util.regex.Pattern.compile("%(?:[0-9]+\\$)?[a-zA-Z]").matcher(value);
        while(matcher.find())found.add(matcher.group());
        java.util.Collections.sort(found);return found;
    }
    private static void require(boolean condition,String message) {if(!condition)throw new IllegalStateException(message);}
    private ChineseLanguageChecks(){}
}
