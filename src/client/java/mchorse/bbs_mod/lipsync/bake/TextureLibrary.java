package mchorse.bbs_mod.lipsync.bake;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.lipsync.Bundled;
import mchorse.bbs_mod.lipsync.phonemes.Viseme;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.utils.resources.MultiLink;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves texture-swap mouth shapes from {@code lipsync.json} or sibling naming conventions.
 */
public class TextureLibrary implements MouthRig<Link>
{
    private final Link closed;
    private final Map<Viseme, Link> own = new EnumMap<>(Viseme.class);
    private final Map<Viseme, Link> textures = new EnumMap<>(Viseme.class);


    public static TextureLibrary of(Link closed)
    {
        return new TextureLibrary(closed);
    }


    public static Link closedTexture(Form form)
    {
        Link link = form.getBasic("texture") instanceof ValueLink value ? value.getOriginalValue() : null;

        if (link == null && form instanceof ModelForm model && BBSModClient.getModels() != null)
        {
            ModelInstance instance = ModelFormRenderer.getModel(model);

            link = instance == null ? null : instance.getTexture();
        }

        return link instanceof MultiLink ? null : link;
    }


    private static Map<String, Link> files(Link folder)
    {
        Map<String, Link> files = new HashMap<>();
        AssetProvider provider = Bundled.provider();

        if (provider == null)
        {
            return files;
        }

        try
        {
            for (Link link : provider.getLinksFromPath(folder, false))
            {
                files.putIfAbsent(MouthProfile.fileName(link).toLowerCase(Locale.ROOT), link);
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return files;
    }


    private TextureLibrary(Link closed)
    {
        this.closed = closed;

        Map<Viseme, Link> picked = MouthProfile.textures(closed);
        Map<String, Link> files = files(closed.parent());

        for (Viseme viseme : Viseme.values())
        {
            Link texture = picked.get(viseme);

            if (texture == null)
            {
                texture = viseme == Viseme.IDLE ? closed : this.byName(files, viseme);
            }

            if (texture != null)
            {
                this.own.put(viseme, texture);
            }
        }

        for (Viseme viseme : Viseme.values())
        {
            Link texture = this.own.get(viseme);

            if (texture == null)
            {
                for (Viseme fallback : viseme.fallbacks())
                {
                    texture = this.own.get(fallback);

                    if (texture != null)
                    {
                        break;
                    }
                }
            }

            this.textures.put(viseme, texture == null ? this.own.get(Viseme.IDLE) : texture);
        }
    }


    @Override
    public boolean isUsable()
    {
        return this.own.size() >= 2;
    }


    @Override
    public Link value(Viseme viseme)
    {
        return this.textures.get(viseme);
    }


    @Override
    public boolean isSmooth()
    {
        return false;
    }


    @Override
    public String source()
    {
        return this.closed.toString();
    }


    @Override
    public int mappedCount()
    {
        return this.own.size();
    }


    public Link closed()
    {
        return this.closed;
    }


    public Link texture(Viseme viseme)
    {
        return this.own.get(viseme);
    }


    private Link byName(Map<String, Link> files, Viseme viseme)
    {
        String name = MouthProfile.fileName(this.closed);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? ".png" : name.substring(dot);
        String stem = (dot < 0 ? name : name.substring(0, dot)).toLowerCase(Locale.ROOT);

        if (stem.equals(Viseme.IDLE.id))
        {
            stem = "";
        }
        else if (stem.endsWith("_" + Viseme.IDLE.id))
        {
            stem = stem.substring(0, stem.length() - Viseme.IDLE.id.length() - 1);
        }

        Link texture = stem.isEmpty() ? null : files.get(stem + "_" + viseme.id + extension.toLowerCase(Locale.ROOT));

        return texture != null ? texture : files.get(viseme.id + extension.toLowerCase(Locale.ROOT));
    }
}
