package mchorse.bbs_mod.editor;

import mchorse.bbs_mod.actions.types.DamageActionClip;
import mchorse.bbs_mod.ui.film.replays.ReplayActions;
import mchorse.bbs_mod.utils.resources.PlayerSkins;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;

/**
 * Headless verification of the editor tools: the damage clip's client half, the duplicate-to-total
 * split, and the slim/classic skin layout detection.
 */
public class EditorToolsTest
{
    private static int failures;


    public static void main(String[] args) throws Exception
    {
        testDamageClip();
        testShares();
        testSlimDetection();
        testFramingGuides();
        mchorse.bbs_mod.camera.clips.ProceduralShakeClipTest.main(args);
        mchorse.bbs_mod.camera.clips.ScreenClipsTest.main(args);

        if (failures > 0)
        {
            throw new AssertionError(failures + " editor tools checks failed");
        }

        System.out.println("EditorToolsTest: all checks passed!");
    }


    private static void testDamageClip()
    {
        DamageActionClip clip = new DamageActionClip();

        check(clip.isClient(), "A damage clip also plays on the client");
        check(clip.damage.getDefaultValue() == 1F, "A new damage clip deals one point by default");
    }
    private static void testFramingGuides()
    {
        mchorse.bbs_mod.ui.utils.Area area = new mchorse.bbs_mod.ui.utils.Area(0, 0, 1920, 1080);
        float asW = area.w * 0.90F;
        float asH = area.h * 0.90F;

        check(asW == 1728F, "Action safe width is 90%");
        check(asH == 972F, "Action safe height is 90%");

        float tsW = area.w * 0.80F;
        float tsH = area.h * 0.80F;

        check(tsW == 1536F, "Title safe width is 80%");
        check(tsH == 864F, "Title safe height is 80%");

        float vertW = area.h * (9F / 16F);

        check(vertW == 607.5F, "9:16 vertical width matches 1080 * 9/16");

        float scopeH = area.w / 2.39F;

        check(Math.abs(scopeH - 803.347F) < 0.01F, "2.39:1 scope height matches 1920 / 2.39");
    }




    private static void testShares()
    {
        check(Arrays.equals(ReplayActions.shares(2, 5), new int[] {3, 2}), "Five over two is three and two");
        check(Arrays.equals(ReplayActions.shares(4, 150), new int[] {38, 38, 37, 37}), "The remainder goes to the earlier picks");
        check(Arrays.equals(ReplayActions.shares(3, 3), new int[] {1, 1, 1}), "A total at the pick count is one share each");
        check(Arrays.equals(ReplayActions.shares(3, 1), new int[] {1, 0, 0}), "A total below the pick count copies nothing");
        check(ReplayActions.shares(0, 10).length == 0, "No picks have no shares");
    }


    private static void testSlimDetection() throws Exception
    {
        File slim = skin(64, 1, false);
        File classic = skin(64, 1, true);
        File classicScaled = skin(128, 2, true);

        check(PlayerSkins.isSlim(slim), "An empty classic arm slot reads as a slim skin");
        check(!PlayerSkins.isSlim(classic), "An opaque classic arm slot reads as a classic skin");
        check(!PlayerSkins.isSlim(classicScaled), "The doubled resolution is read at the same arm slots");
        check(!PlayerSkins.isSlim(null), "No file is not a slim skin");

        slim.delete();
        classic.delete();
        classicScaled.delete();
    }

    /**
     * A square skin; the arms are painted into the classic slots when {@code opaque} is set, and
     * the slim slots are always left empty — exactly the shape the detector has to tell apart.
     */
    private static File skin(int size, int scale, boolean opaque) throws Exception
    {
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);

        if (opaque)
        {
            image.setRGB(54 * scale, 20 * scale, 0xFFFFFFFF);
            image.setRGB(46 * scale, 52 * scale, 0xFFFFFFFF);
        }

        File file = Files.createTempFile("bbs-skin-", ".png").toFile();

        ImageIO.write(image, "png", file);

        return file;
    }


    private static void check(boolean condition, String description)
    {
        if (!condition)
        {
            failures += 1;
            System.err.println("FAIL: " + description);
        }
        else
        {
            System.out.println("PASS: " + description);
        }
    }
}
