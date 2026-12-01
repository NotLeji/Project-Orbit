package mchorse.bbs_mod.lipsync.phonemes;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.utils.IOUtils;

import java.io.File;
import java.io.IOException;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Maps Unicode letters and spelled digits to {@link Viseme} shapes and relative weights.
 */
public class LetterMap
{
    public static final float WEIGHT_VOWEL = 1.5F;
    public static final float WEIGHT_SONORANT = 1.2F;
    public static final float WEIGHT_STOP = 0.5F;
    public static final float WEIGHT_DEFAULT = 1F;

    private static final String VOWELS = "aeiouyáàâãäåæéèêëíìîïóòôõöøœúùûüýÿıąęėįūōəаеёиоуыэюяєіїўәөұүӣӯაეიოუ";
    private static final String SONORANTS = "lrmnwłñйлрнмლრმნ";
    private static final String STOPS = "pbtdkgqпбтдкгқғბპდთტგკქ";
    private static final int MAX_DEPTH = 8;

    private final Map<Integer, Viseme> letters = new HashMap<>();
    private final Map<Integer, String> digits = new HashMap<>();
    private final Set<Integer> vowels = new HashSet<>();
    private final Set<Integer> sonorants = new HashSet<>();
    private final Set<Integer> stops = new HashSet<>();


    /**
     * Loads a letter table from user overrides or bundled assets.
     */
    public static LetterMap load(String id) throws IOException
    {
        return fromJson(id, LetterMap::source);
    }


    /**
     * Loads a letter table using a custom JSON resolver for {@code id} and its {@code extends} chain.
     */
    public static LetterMap fromJson(String id, Function<String, String> source) throws IOException
    {
        LetterMap map = new LetterMap();

        map.read(id, source, 0);

        return map;
    }


    private static String source(String id)
    {
        File override = new File(Bundled.folder(), "letters/" + id + ".json");

        if (override.isFile())
        {
            try
            {
                return IOUtils.readText(override);
            }
            catch (Exception e)
            {
                System.err.println("[lipsync] Failed to read " + override + ", using bundled table");
                e.printStackTrace();
            }
        }

        try
        {
            return Bundled.read("letters/" + id + ".json");
        }
        catch (IOException e)
        {
            return null;
        }
    }


    static int strip(int letter)
    {
        String text = new String(Character.toChars(letter));
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);

        for (int i = 0; i < decomposed.length(); )
        {
            int point = decomposed.codePointAt(i);
            int type = Character.getType(point);

            if (type != Character.NON_SPACING_MARK && type != Character.COMBINING_SPACING_MARK && type != Character.ENCLOSING_MARK)
            {
                return point;
            }

            i += Character.charCount(point);
        }

        return letter;
    }


    private LetterMap()
    {
        VOWELS.codePoints().forEach(this.vowels::add);
        SONORANTS.codePoints().forEach(this.sonorants::add);
        STOPS.codePoints().forEach(this.stops::add);
    }


    private void read(String id, Function<String, String> source, int depth) throws IOException
    {
        String json = source.apply(id);

        if (json == null)
        {
            throw new IOException("No letter table \"" + id + "\"");
        }

        JsonObject object = JsonParser.parseString(json).getAsJsonObject();

        if (object.has("extends") && depth < MAX_DEPTH)
        {
            this.read(object.get("extends").getAsString(), source, depth + 1);
        }

        if (object.has("letters"))
        {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("letters").entrySet())
            {
                Viseme viseme = Viseme.byId(entry.getValue().getAsString());
                String key = entry.getKey().toLowerCase(Locale.ROOT);

                if (viseme != null && !key.isEmpty())
                {
                    this.letters.put(key.codePointAt(0), viseme);
                }
            }
        }

        if (object.has("digits"))
        {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("digits").entrySet())
            {
                if (!entry.getKey().isEmpty())
                {
                    this.digits.put(entry.getKey().codePointAt(0), entry.getValue().getAsString().toLowerCase(Locale.ROOT));
                }
            }
        }

        this.addAll(object, "vowels", this.vowels);
        this.addAll(object, "sonorants", this.sonorants);
        this.addAll(object, "stops", this.stops);
    }


    private void addAll(JsonObject object, String key, Set<Integer> set)
    {
        if (object.has(key))
        {
            object.get(key).getAsString().toLowerCase(Locale.ROOT).codePoints().forEach(set::add);
        }
    }


    public Viseme viseme(int letter)
    {
        Viseme viseme = this.letters.get(letter);

        if (viseme == null)
        {
            int base = strip(letter);

            if (base != letter)
            {
                viseme = this.letters.get(base);
            }
        }

        return viseme;
    }


    public float weight(int letter)
    {
        int base = strip(letter);

        if (this.vowels.contains(letter) || this.vowels.contains(base))
        {
            return WEIGHT_VOWEL;
        }

        if (this.sonorants.contains(letter) || this.sonorants.contains(base))
        {
            return WEIGHT_SONORANT;
        }

        if (this.stops.contains(letter) || this.stops.contains(base))
        {
            return WEIGHT_STOP;
        }

        return WEIGHT_DEFAULT;
    }


    public int[] letters(String word)
    {
        if (word.startsWith("["))
        {
            return new int[] {'a'};
        }

        StringBuilder builder = new StringBuilder();

        word.toLowerCase(Locale.ROOT).codePoints().forEach((point) ->
        {
            String spelled = this.digits.get(point);

            if (spelled != null)
            {
                spelled.codePoints().filter(Character::isLetter).forEach(builder::appendCodePoint);
            }
            else if (Character.isLetter(point))
            {
                builder.appendCodePoint(point);
            }
        });

        return builder.codePoints().toArray();
    }
}
