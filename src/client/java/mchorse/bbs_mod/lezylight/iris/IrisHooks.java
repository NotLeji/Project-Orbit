package mchorse.bbs_mod.lezylight.iris;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;

/**
 * Direct Iris API calls isolated behind {@link IrisCompat}.
 */
final class IrisHooks
{
    static boolean packInUse()
    {
        try
        {
            return IrisApi.getInstance().isShaderPackInUse();
        }
        catch (Throwable ignored)
        {
            return false;
        }
    }


    static String packName()
    {
        try
        {
            String name = Iris.getCurrentPackName();

            return name == null ? "" : name;
        }
        catch (Throwable ignored)
        {
            return "";
        }
    }


    private IrisHooks()
    {}
}
