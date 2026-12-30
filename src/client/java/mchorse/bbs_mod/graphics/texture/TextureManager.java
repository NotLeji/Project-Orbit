package mchorse.bbs_mod.graphics.texture;

import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mcp.vision.McpVisionRenderer;
import mchorse.bbs_mod.resources.AssetProvider;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.vfx.smear.DissolveTexture;
import mchorse.bbs_mod.vfx.smear.SmearRenderState;
import mchorse.bbs_mod.ui.forms.FormThumbnailCache;
import mchorse.bbs_mod.utils.BBSExecutors;
import mchorse.bbs_mod.utils.BBSLog;
import mchorse.bbs_mod.utils.IOUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.resources.FilteredLink;
import mchorse.bbs_mod.utils.resources.GifFrames;
import mchorse.bbs_mod.utils.resources.MultiLink;
import mchorse.bbs_mod.utils.resources.MultiLinkThread;
import mchorse.bbs_mod.utils.resources.Pixels;
import mchorse.bbs_mod.utils.resources.TextureProcessor;
import mchorse.bbs_mod.utils.watchdog.IWatchDogListener;
import mchorse.bbs_mod.utils.watchdog.WatchDogEvent;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;

public class TextureManager implements IWatchDogListener
{
    public final Map<Link, Texture> textures = new HashMap<>();
    public final Map<Link, AnimatedTexture> animatedTextures = new HashMap<>();

    /**
     * Variant copies of loaded textures (link &rarr; variant key &rarr; texture), used by the
     * material PBR sliders: Iris caches PBR holders by the albedo's GL id, so a material with
     * its own slider values needs its own GL texture. The variant key encodes the slider
     * values — moving a slider lands on a NEW id, which is how edits invalidate Iris' cache.
     * A few variants per link are kept; older ones are deleted.
     */
    private final Map<Link, LinkedHashMap<String, Texture>> variants = new HashMap<>();

    /**
     * Links whose asset couldn't be read. The error texture stands in for them, but it must NEVER
     * be stored as their value: it is ONE shared texture, while everything inside {@link #textures},
     * {@link #animatedTextures} and {@link #variants} is owned there and deleted with its link.
     * Storing the stand-in among them let a single link's deletion (Iris closing a PBR wrapper, the
     * watchdog seeing a file change, the reload button) kill it for every other missing texture at
     * once — and a deleted texture keeps id -1, which the shader binds on every draw that follows.
     */
    private final Set<Link> failed = new HashSet<>();
    private final Map<Link, Object> pendingAsync = new ConcurrentHashMap<>();
    private final Map<Link, Integer> linkGenerations = new ConcurrentHashMap<>();

    public AssetProvider provider;

    private Texture error;
    private Texture loading;
    private TextureExtruder extruder = new TextureExtruder();
    private int tick;
    private Texture lastBound;
    private boolean errorBound;
    private boolean loadingBound;
    private volatile int generation;

    public TextureManager(AssetProvider provider)
    {
        this.provider = provider;
    }

    public TextureExtruder getExtruder()
    {
        return this.extruder;
    }

    public Texture getError()
    {
        if (this.error != null && !this.error.isValid())
        {
            /* Somebody deleted the stand-in — rebuild it instead of handing out a dead GL id. */
            this.error = null;
        }

        if (this.error == null)
        {
            try
            {
                Pixels pixels = Pixels.fromSize(16, 16);
                Color a = new Color().set(0xff009fe0);
                Color b = new Color().set(0xffe00073);

                for (int x = 0; x < pixels.width; x++)
                {
                    for (int y = 0; y < pixels.height; y++)
                    {
                        Color color = a;

                        if ((x / 4) % 2 == 0 ^ (y / 4) % 2 == 0)
                        {
                            color = b;
                        }

                        pixels.setColor(x, y, color);
                    }
                }

                pixels.rewindBuffer();

                Texture texture = new Texture();
                texture.setFilter(GL11.GL_NEAREST);
                texture.uploadTexture(pixels);
                texture.unbind();

                this.error = texture;
            }
            catch (Exception e)
            {
                e.printStackTrace();
            }
        }

        return this.error;
    }

    public Texture getLoading()
    {
        if (this.loading != null && !this.loading.isValid())
        {
            this.loading = null;
        }

        if (this.loading == null)
        {
            Pixels pixels = Pixels.fromSize(1, 1);

            pixels.rewindBuffer();

            Texture texture = new Texture();

            texture.setFilter(GL11.GL_NEAREST);
            texture.uploadTexture(pixels);
            texture.unbind();

            this.loading = texture;
        }

        return this.loading;
    }


    public boolean isPending(Link link)
    {
        return link != null && (this.pendingAsync.containsKey(link) || (link instanceof MultiLink multi && MultiLinkThread.isPending(multi)));
    }


    public void resetErrorBound()
    {
        this.errorBound = false;
        this.loadingBound = false;
    }

    public boolean wasErrorBound()
    {
        return this.errorBound;
    }

    public boolean wasLoadingBound()
    {
        return this.loadingBound;
    }

    private Texture markErrorBound()
    {
        this.errorBound = true;

        return this.getError();
    }

    private Texture markLoadingBound()
    {
        this.loadingBound = true;

        return this.getLoading();
    }

    public void bindTexture(Link texture)
    {
        this.bindTexture(texture, 0);
    }

    public void bindTexture(Link texture, int unit)
    {
        this.bindTexture(this.getTexture(texture), unit);
    }

    public void bindTexture(Texture texture)
    {
        this.bindTexture(texture, 0);
    }

    public void bindTexture(Texture texture, int unit)
    {
        BBSRendering.trackTexture(texture);

        if (unit == 0)
        {
            this.lastBound = texture;
        }

        if (this.error != null && texture == this.error)
        {
            this.errorBound = true;
        }

        RenderSystem.setShaderTexture(unit, texture.id);
    }

    /**
     * The texture most recently bound to unit 0 through this manager. Model renderers use it
     * to reach the {@link Texture} of the form's base texture (bound before the model draws)
     * when a material doesn't resolve its own override.
     */
    public Texture getLastBound()
    {
        return this.lastBound;
    }

    public void bind(Link texture)
    {
        this.getTexture(texture).bind();
    }

    public void bind(Link texture, int unit)
    {
        this.getTexture(texture).bind(unit);
    }

    public boolean has(Link link)
    {
        return this.getTexture(link) != this.getError();
    }

    public void delete(Link link)
    {
        this.linkGenerations.merge(link, 1, Integer::sum);
        this.pendingAsync.remove(link);
        this.failed.remove(link);

        Texture texture = this.textures.remove(link);

        if (texture != null)
        {
            texture.delete();
        }

        AnimatedTexture animatedTexture = this.animatedTextures.remove(link);

        if (animatedTexture != null)
        {
            animatedTexture.delete();
        }

        this.deleteVariants(link);
        FormThumbnailCache.invalidateLink(link);
    }

    private void deleteVariants(Link link)
    {
        LinkedHashMap<String, Texture> byKey = this.variants.remove(link);

        if (byKey != null)
        {
            for (Texture variant : byKey.values())
            {
                variant.delete();
            }
        }
    }

    /**
     * A separate GL copy of the texture under the given variant key, loaded from the same
     * pixels. Returns the error texture when the source can't be read.
     */
    public Texture getVariant(Link link, String key)
    {
        if (this.failed.contains(link))
        {
            return this.markErrorBound();
        }

        LinkedHashMap<String, Texture> byKey = this.variants.computeIfAbsent(link, (l) -> new LinkedHashMap<>());
        Texture texture = byKey.get(key);

        if (texture == null)
        {
            Pixels pixels;

            try
            {
                pixels = this.getPixels(link);
            }
            catch (Exception e)
            {
                pixels = null;
            }

            if (pixels == null)
            {
                this.failed.add(link);

                return this.markErrorBound();
            }

            texture = Texture.textureFromPixels(pixels, GL11.GL_NEAREST);

            byKey.put(key, texture);

            /* Slider drags walk through many intermediate values; keep the tail short. */
            Iterator<Texture> it = byKey.values().iterator();

            while (byKey.size() > 4 && it.hasNext())
            {
                Texture old = it.next();

                it.remove();
                old.delete();
            }
        }

        return texture;
    }

    public Texture createTexture(Link link)
    {
        return this.createTexture(link, GL11.GL_NEAREST);
    }

    public Texture createTexture(Link link, int filter)
    {
        Texture texture = this.textures.get(link);

        if (texture == null)
        {
            texture = new Texture();
            texture.setFilter(filter);

            this.textures.put(link, texture);
            this.failed.remove(link);
        }

        FormThumbnailCache.invalidateLink(link);

        return texture;
    }

    public Pixels getPixels(Link link) throws Exception
    {
        Pixels pixels;

        if (Link.COLOR.equals(link.source))
        {
            pixels = Pixels.fromSize(1, 1);
            pixels.setColor(0, 0, new Color().set((int) Long.parseLong(link.path, 16)));
            pixels.rewindBuffer();

            return pixels;
        }

        if (link instanceof MultiLink)
        {
            pixels = MultiLinkThread.getStreamForMultiLink((MultiLink) link);
        }
        else
        {
            try (InputStream asset = this.provider.getAsset(link))
            {
                pixels = Pixels.fromPNGStream(asset);
            }
        }

        return pixels;
    }

    public Texture getTexture(Link link)
    {
        return this.getTexture(link, GL11.GL_NEAREST);
    }

    public Texture getTexture(Link link, int filter)
    {
        return this.getTexture(link, filter, false);
    }

    public Texture getTexture(Link link, int filter, boolean silent)
    {
        Texture texture = this.get(link);

        if (texture == null)
        {
            if (this.failed.contains(link))
            {
                /* Asked before and the asset wasn't there — don't re-read the file every frame. */
                return this.markErrorBound();
            }

            if (link instanceof MultiLink multi)
            {
                boolean syncCapture = BBSModClient.isCapturingFrames() || McpVisionRenderer.isRendering();

                if (!syncCapture && MultiLinkThread.isPending(multi))
                {
                    return this.markLoadingBound();
                }

                try
                {
                    Pixels pixels = syncCapture
                        ? TextureProcessor.process(multi)
                        : this.getPixels(link);

                    if (pixels == null)
                    {
                        if (!syncCapture)
                        {
                            /* Queued asynchronously on MultiLinkThread — do not pollute failed set. */
                            return this.markLoadingBound();
                        }

                        this.failed.add(link);

                        return this.markErrorBound();
                    }

                    texture = Texture.textureFromPixels(pixels, filter);
                    this.textures.put(link, texture);
                }
                catch (Exception e)
                {
                    if (!silent)
                    {
                        BBSLog.warnOnce("tex:multi:" + link, "TEXTURE", "MULTILINK_LOAD_FAIL", "link", link, "err", e.getMessage());
                    }

                    this.failed.add(link);

                    return this.markErrorBound();
                }
            }
            else if (!Link.COLOR.equals(link.source) && !BBSModClient.isCapturingFrames() && !McpVisionRenderer.isRendering())
            {
                this.queueAsyncLoad(link, filter, silent);

                return this.markLoadingBound();
            }
            else
            {
                try
                {
                    if (GifFrames.isGif(link))
                    {
                        try (InputStream stream = this.provider.getAsset(link))
                        {
                            AnimatedTexture animatedTexture = AnimatedTexture.fromGif(stream);

                            this.animatedTextures.put(link, animatedTexture);

                            return animatedTexture.getTexture(this.tick);
                        }
                        catch (Exception e)
                        {
                            if (!silent)
                            {
                                BBSLog.warnOnce("tex:gif:" + link, "TEXTURE", "GIF_LOAD_FAIL", "link", link, "err", e.getMessage());
                            }
                        }
                    }

                    Pixels pixels = this.getPixels(link);

                    if (pixels != null)
                    {
                        if (!link.source.startsWith("http"))
                        {
                            try (InputStream stream = this.provider.getAsset(new Link(link.source, link.path + ".mcmeta")))
                            {
                                AnimatedTexture animatedTexture = AnimatedTexture.load(stream, pixels);

                                texture = animatedTexture.getTexture(this.tick);
                                this.animatedTextures.put(link, animatedTexture);
                                pixels.delete();

                                return texture;
                            }
                            catch (Exception e)
                            {}
                        }

                        texture = Texture.textureFromPixels(pixels, filter);
                        this.textures.put(link, texture);
                    }
                    else
                    {
                        this.failed.add(link);

                        return this.markErrorBound();
                    }
                }
                catch (Exception e)
                {
                    if (!silent)
                    {
                        BBSLog.warnOnce("tex:load:" + link, "TEXTURE", "LOAD_FAIL", "link", link, "err", e.getMessage());
                    }

                    this.failed.add(link);

                    return this.markErrorBound();
                }
            }
        }

        if (SmearRenderState.active && SmearRenderState.dissolve > 0F && texture != null)
        {
            Texture holed = DissolveTexture.get(link, SmearRenderState.dissolve, texture);

            if (holed != texture)
            {
                return holed;
            }
        }

        return texture;
    }

    public Texture get(Link link)
    {
        if (this.animatedTextures.containsKey(link))
        {
            Texture texture = this.animatedTextures.get(link).getTexture(this.tick);

            return texture == null ? this.markErrorBound() : texture;
        }

        return this.textures.get(link);
    }

    private boolean isTaskCurrent(Link link, int taskGen, int taskLinkGen)
    {
        return taskGen == this.generation && taskLinkGen == this.linkGenerations.getOrDefault(link, 0);
    }


    private void queueAsyncLoad(Link link, int filter, boolean silent)
    {
        Object token = new Object();

        if (this.pendingAsync.putIfAbsent(link, token) != null)
        {
            return;
        }

        final int taskGen = this.generation;
        final int taskLinkGen = this.linkGenerations.getOrDefault(link, 0);

        try
        {
            BBSExecutors.io().submit(() ->
            {
                boolean handedOff = false;

                try
                {
                    if (!this.isTaskCurrent(link, taskGen, taskLinkGen))
                    {
                        return;
                    }

                    if (GifFrames.isGif(link))
                    {
                        try (InputStream stream = this.provider.getAsset(link))
                        {
                            GifFrames gif = GifFrames.read(stream);

                            if (!this.isTaskCurrent(link, taskGen, taskLinkGen))
                            {
                                gif.strip.delete();

                                return;
                            }

                            handedOff = true;
                            TextureUploadQueue.add(taskGen, () -> this.isTaskCurrent(link, taskGen, taskLinkGen) ? taskGen : -1, () ->
                            {
                                try
                                {
                                    AnimatedTexture animatedTexture = AnimatedTexture.fromGifFrames(gif);
                                    AnimatedTexture prev = this.animatedTextures.put(link, animatedTexture);

                                    if (prev != null)
                                    {
                                        prev.delete();
                                    }

                                    this.failed.remove(link);
                                    FormThumbnailCache.invalidateLink(link);
                                }
                                catch (Exception e)
                                {
                                    this.failed.add(link);
                                }
                                finally
                                {
                                    this.pendingAsync.remove(link, token);
                                }
                            }, () ->
                            {
                                gif.strip.delete();
                                this.pendingAsync.remove(link, token);
                            });

                            return;
                        }
                        catch (Exception e)
                        {
                            if (!silent)
                            {
                                BBSLog.warnOnce("tex:gif:" + link, "TEXTURE", "GIF_LOAD_FAIL", "link", link, "err", e.getMessage());
                            }
                        }
                    }

                    Pixels decoded;

                    try (InputStream asset = this.provider.getAsset(link))
                    {
                        decoded = Pixels.fromPNGStream(asset);
                    }

                    String mcmeta = null;

                    if (!link.source.startsWith("http"))
                    {
                        try (InputStream metaStream = this.provider.getAsset(new Link(link.source, link.path + ".mcmeta")))
                        {
                            mcmeta = IOUtils.readText(metaStream);
                        }
                        catch (Exception ignored)
                        {}
                    }

                    final Pixels pixels = decoded;
                    final String mcmetaText = mcmeta;

                    if (!this.isTaskCurrent(link, taskGen, taskLinkGen))
                    {
                        pixels.delete();

                        return;
                    }

                    handedOff = true;
                    TextureUploadQueue.add(taskGen, () -> this.isTaskCurrent(link, taskGen, taskLinkGen) ? taskGen : -1, () ->
                    {
                        boolean consumed = false;

                        try
                        {
                            if (mcmetaText != null)
                            {
                                try
                                {
                                    AnimatedTexture animatedTexture = AnimatedTexture.loadFromText(mcmetaText, pixels);
                                    AnimatedTexture prev = this.animatedTextures.put(link, animatedTexture);

                                    if (prev != null)
                                    {
                                        prev.delete();
                                    }

                                    pixels.delete();
                                    consumed = true;
                                    this.failed.remove(link);
                                    FormThumbnailCache.invalidateLink(link);

                                    return;
                                }
                                catch (Exception ignored)
                                {}
                            }

                            Texture loaded = Texture.textureFromPixels(pixels, filter);
                            consumed = true;
                            Texture prev = this.textures.put(link, loaded);

                            if (prev != null)
                            {
                                prev.delete();
                            }

                            this.failed.remove(link);
                            FormThumbnailCache.invalidateLink(link);
                        }
                        finally
                        {
                            if (!consumed)
                            {
                                pixels.delete();
                            }

                            this.pendingAsync.remove(link, token);
                        }
                    }, () ->
                    {
                        pixels.delete();
                        this.pendingAsync.remove(link, token);
                    });
                }
                catch (Exception e)
                {
                    if (!silent)
                    {
                        BBSLog.warnOnce("tex:load:" + link, "TEXTURE", "LOAD_FAIL", "link", link, "err", e.getMessage());
                    }

                    MinecraftClient client = MinecraftClient.getInstance();

                    if (client != null)
                    {
                        handedOff = true;
                        client.execute(() ->
                        {
                            try
                            {
                                if (this.isTaskCurrent(link, taskGen, taskLinkGen))
                                {
                                    this.failed.add(link);
                                }
                            }
                            finally
                            {
                                this.pendingAsync.remove(link, token);
                            }
                        });
                    }
                }
                finally
                {
                    if (!handedOff)
                    {
                        this.pendingAsync.remove(link, token);
                    }
                }
            });
        }
        catch (RejectedExecutionException e)
        {
            this.pendingAsync.remove(link, token);
        }
    }


    /**
     * Invalidate cached MultiLink textures referencing {@code childLink} so they recomposite
     * once a deferred layer (such as a downloaded player skin) arrives.
     */
    public void invalidateMultiLinksReferencing(Link childLink)
    {
        if (childLink == null)
        {
            return;
        }

        List<Link> toRemove = new ArrayList<>();

        for (Link link : this.textures.keySet())
        {
            if (link instanceof MultiLink multi)
            {
                for (FilteredLink child : multi.children)
                {
                    if (childLink.equals(child.path))
                    {
                        toRemove.add(link);

                        break;
                    }
                }
            }
        }

        for (Link link : toRemove)
        {
            this.delete(link);
        }
    }


    public void delete()
    {
        this.generation += 1;
        this.pendingAsync.clear();
        this.linkGenerations.clear();
        MultiLinkThread.clear();
        TextureUploadQueue.clear();

        if (this.error != null)
        {
            this.error.delete();
            this.error = null;
        }

        if (this.loading != null)
        {
            this.loading.delete();
            this.loading = null;
        }

        for (Texture texture : this.textures.values())
        {
            texture.delete();
        }

        for (AnimatedTexture animatedTexture : this.animatedTextures.values())
        {
            animatedTexture.delete();
        }

        for (LinkedHashMap<String, Texture> byKey : this.variants.values())
        {
            for (Texture variant : byKey.values())
            {
                variant.delete();
            }
        }

        this.variants.clear();
        this.textures.clear();
        this.animatedTextures.clear();
        this.failed.clear();
        this.extruder.deleteAll();
    }

    public void update()
    {
        this.tick += 1;
    }

    /**
     * Watch dog listener implementation. This method should reload any texture
     * from "assets" source (which is in game's assets folder).
     */
    @Override
    public void accept(Path path, WatchDogEvent event)
    {
        Link link = BBSMod.getProvider().getLink(path.toFile());

        if (link == null)
        {
            return;
        }

        if (link.path.endsWith(".mcmeta"))
        {
            link = new Link(link.source, StringUtils.removeExtension(link.path));
        }

        this.linkGenerations.merge(link, 1, Integer::sum);
        this.pendingAsync.remove(link);
        this.failed.remove(link);

        Texture texture = this.textures.remove(link);

        if (texture != null)
        {
            texture.delete();
        }

        AnimatedTexture remove = this.animatedTextures.remove(link);

        if (remove != null)
        {
            remove.delete();
        }

        this.deleteVariants(link);
        this.extruder.delete(link);
        FormThumbnailCache.invalidateLink(link);
    }
}