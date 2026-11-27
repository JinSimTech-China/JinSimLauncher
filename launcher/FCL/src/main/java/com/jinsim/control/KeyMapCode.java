package com.jinsim.control;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.tungsten.fcl.control.data.ControlViewGroup;
import com.tungsten.fcl.setting.Controller;
import com.tungsten.fclcore.fakefx.collections.FXCollections;
import com.tungsten.fclcore.util.gson.fakefx.factories.JavaFxPropertyTypeAdapterFactory;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.zip.CRC32;

/**
 * 键位码：把一套控制布局压成一段可粘贴的短文本。
 *
 * 格式  JSLK1-<base64url(JSON)>-<6位CRC32>
 * JSON  {"n":"布局名","g":[布局组...]}
 * CRC 保证粘贴时截断/漏字符能被识别，不会静默导入半套按键。
 */
public class KeyMapCode {

    private static final String PREFIX = "JSLK1-";

    private static final Gson GSON = new GsonBuilder()
            .registerTypeAdapterFactory(new JavaFxPropertyTypeAdapterFactory(true, true))
            .create();

    private static final Type GROUP_LIST = new TypeToken<List<ControlViewGroup>>() {}.getType();

    public static String encode(Controller controller) {
        JsonObject root = new JsonObject();
        root.addProperty("n", controller.getName() == null ? "" : controller.getName());
        JsonArray groups = JsonParser.parseString(GSON.toJson(controller.viewGroups())).getAsJsonArray();
        root.add("g", groups);
        String body = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
        return PREFIX + body + "-" + crc(body);
    }

    public static boolean looksLikeCode(String text) {
        return text != null && text.trim().replaceAll("\\s", "").startsWith(PREFIX);
    }

    public static Controller decode(String code) throws IllegalArgumentException {
        String clean = code.trim().replaceAll("\\s", "");
        if (!clean.startsWith(PREFIX)) throw new IllegalArgumentException("不是键位码");
        int sep = clean.lastIndexOf('-');
        if (sep <= PREFIX.length()) throw new IllegalArgumentException("键位码不完整");
        String body = clean.substring(PREFIX.length(), sep);
        String check = clean.substring(sep + 1);
        if (!crc(body).equalsIgnoreCase(check)) throw new IllegalArgumentException("键位码校验失败");

        String json;
        try {
            json = new String(Base64.getUrlDecoder().decode(body), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("键位码内容损坏");
        }
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        String name = root.has("n") ? root.get("n").getAsString() : "";
        List<ControlViewGroup> groups = GSON.fromJson(root.get("g"), GROUP_LIST);
        if (groups == null || groups.isEmpty()) throw new IllegalArgumentException("键位码里没有按键");

        Controller controller = new Controller(name.isEmpty() ? "键位码导入" : name);
        controller.setViewGroups(FXCollections.observableArrayList(groups));
        return controller;
    }

    private static String crc(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.UTF_8));
        return String.format("%06x", crc.getValue() & 0xFFFFFF);
    }
}
