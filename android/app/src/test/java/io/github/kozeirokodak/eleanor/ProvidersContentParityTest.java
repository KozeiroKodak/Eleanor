package io.github.kozeirokodak.eleanor;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertTrue;

/**
 * Kaizen core 52 regression guard: the published modules/content.json must parse with the
 * SAME JSON API the Android app uses at runtime (org.json getBoolean/getInt). The core 51
 * content shipped numeric 1/0 in providers/discovery/routing flag fields; org.json getBoolean
 * rejects numbers, which broke module loading on device. This test runs the real Android
 * parser classes' contract against the real repository content and fails on any numeric flag.
 */
public class ProvidersContentParityTest {

    private static JSONObject rootContent() throws Exception {
        Path base = Paths.get(System.getProperty("user.dir"));
        Path path = base.resolve("../../modules/content.json");
        if (!Files.isRegularFile(path)) path = base.resolve("modules/content.json");
        assertTrue("modules/content.json not found from " + base, Files.isRegularFile(path));
        return new JSONObject(new String(Files.readAllBytes(path), StandardCharsets.UTF_8));
    }

    @Test
    public void providersFlagsParseWithAndroidGetBoolean() throws Exception {
        JSONObject providers = rootContent().getJSONObject("modules").getJSONObject("providers");

        JSONObject discovery = providers.getJSONObject("discovery");
        assertTrue("discovery.enabled must parse via getBoolean", discovery.getBoolean("enabled"));

        JSONArray list = providers.getJSONArray("providers");
        assertTrue("providers list must not be empty", list.length() > 0);
        for (int i = 0; i < list.length(); i++) {
            JSONObject provider = list.getJSONObject(i);
            // getBoolean throws JSONException on numeric flags — the exact runtime failure fixed in core 52.
            provider.getBoolean("enabled");
            provider.getInt("priority");
        }

        JSONObject routing = providers.getJSONObject("routing");
        routing.getBoolean("autoSelect");
        routing.getBoolean("preferFree");
        routing.getInt("maxRetries");
        routing.getInt("timeoutSeconds");
    }

    @Test
    public void voiceModuleParsesWithAndroidApi() throws Exception {
        JSONObject voice = rootContent().getJSONObject("modules").getJSONObject("voice");
        voice.getInt("version");
        int endSilence = voice.getInt("end_silence_ms");
        assertTrue("end_silence_ms must stay within the validated range [800,3000]", endSilence >= 800 && endSilence <= 3000);
    }
}
