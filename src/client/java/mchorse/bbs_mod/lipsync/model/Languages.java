package mchorse.bbs_mod.lipsync.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.LipSyncSettings;
import mchorse.bbs_mod.lipsync.phonemes.LetterMap;
import net.minecraft.client.MinecraftClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * Registry of supported lip-sync languages and multilingual letter-table resolution.
 */
public class Languages
{
    public static final String FALLBACK = "en";

    private static List<Language> all;


    public static synchronized List<Language> all()
    {
        if (all == null)
        {
            try
            {
                all = Collections.unmodifiableList(fromJson(Bundled.read("languages.json")));
            }
            catch (Exception e)
            {
                e.printStackTrace();
                all = Collections.emptyList();
            }
        }

        return all;
    }


    public static Language byCode(String code)
    {
        if (code == null || code.isBlank())
        {
            return null;
        }

        String normalized = code.trim();

        for (Language language : all())
        {
            if (language.code().equalsIgnoreCase(normalized))
            {
                return language;
            }
        }

        return null;
    }


    /**
     * Returns the selected language, falling back to auto-detect, then game language, then English.
     */
    public static Language current()
    {
        Language language = byCode(LipSyncSettings.language());

        if (language == null)
        {
            language = byCode(Language.AUTO_CODE);
        }

        if (language == null)
        {
            language = detect();
        }

        if (language == null)
        {
            language = byCode(FALLBACK);
        }

        if (language == null && !all().isEmpty())
        {
            language = all().get(0);
        }

        return language;
    }


    /**
     * Returns the non-auto language matching Minecraft's current locale, or {@code null}.
     */
    public static Language detect()
    {
        String game;

        try
        {
            MinecraftClient client = MinecraftClient.getInstance();

            game = client == null || client.getLanguageManager() == null ? null : client.getLanguageManager().getLanguage();
        }
        catch (Throwable e)
        {
            game = null;
        }

        if (game == null || game.isBlank())
        {
            return null;
        }

        int underscore = game.indexOf('_');
        String prefix = (underscore > 0 ? game.substring(0, underscore) : game).toLowerCase(Locale.ROOT);

        for (Language language : all())
        {
            if (language.isAuto())
            {
                continue;
            }

            if (language.game().contains(prefix) || language.code().equalsIgnoreCase(prefix))
            {
                return language;
            }
        }

        return null;
    }


    public static List<Language> fromJson(String json)
    {
        List<Language> languages = new ArrayList<>();
        JsonArray array = JsonParser.parseString(json).getAsJsonArray();

        for (JsonElement element : array)
        {
            JsonObject object = element.getAsJsonObject();
            String code = object.get("code").getAsString();
            String name = object.get("name").getAsString();
            List<String> game = new ArrayList<>();

            if (object.has("game"))
            {
                for (JsonElement entry : object.getAsJsonArray("game"))
                {
                    game.add(entry.getAsString().toLowerCase(Locale.ROOT));
                }
            }

            String letters = object.has("letters") ? object.get("letters").getAsString() : code;

            languages.add(new Language(code, name, Collections.unmodifiableList(game), letters));
        }

        return languages;
    }


    /**
     * Resolves a letter table for recognized audio using the selected or detected language,
     * falling back to {@code cyrillic} or {@code latin} based on the transcribed word script.
     */
    public static LetterMap resolveLetterMap(String selectedCode, String detectedCode, List<Word> words) throws IOException
    {
        return resolveLetterMap(selectedCode, detectedCode, words, all(), (id) ->
        {
            try
            {
                return LetterMap.load(id);
            }
            catch (IOException e)
            {
                return null;
            }
        });
    }


    public static LetterMap resolveLetterMap(
        String selectedCode,
        String detectedCode,
        List<Word> words,
        List<Language> languages,
        Function<String, LetterMap> loader
    ) throws IOException
    {
        Set<String> candidates = new LinkedHashSet<>();
        String selected = normalizeCode(selectedCode);
        String detected = normalizeCode(detectedCode);

        if (!selected.isEmpty() && !Language.AUTO_CODE.equals(selected))
        {
            addLanguageCandidates(candidates, languages, selected);
        }

        if (!detected.isEmpty() && !Language.AUTO_CODE.equals(detected))
        {
            addLanguageCandidates(candidates, languages, detected);
        }

        candidates.add(containsCyrillic(words) ? "cyrillic" : "latin");
        candidates.add("latin");

        for (String id : candidates)
        {
            LetterMap map = loader.apply(id);

            if (map != null)
            {
                return map;
            }
        }

        throw new IOException("No letter table available for selected=" + selectedCode + ", detected=" + detectedCode);
    }


    private static void addLanguageCandidates(Set<String> candidates, List<Language> languages, String code)
    {
        for (Language language : languages)
        {
            if (language.code().equalsIgnoreCase(code) && language.letters() != null && !language.letters().isBlank())
            {
                candidates.add(language.letters());
            }
        }

        candidates.add(code);
    }


    private static String normalizeCode(String code)
    {
        return code == null ? "" : code.trim().toLowerCase(Locale.ROOT);
    }


    private static boolean containsCyrillic(List<Word> words)
    {
        if (words == null)
        {
            return false;
        }

        for (Word word : words)
        {
            String text = word.text();

            if (text == null)
            {
                continue;
            }

            for (int i = 0; i < text.length(); )
            {
                int cp = text.codePointAt(i);

                if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.CYRILLIC)
                {
                    return true;
                }

                i += Character.charCount(cp);
            }
        }

        return false;
    }
}
