package mchorse.bbs_mod.obj;

import mchorse.bbs_mod.resources.Link;

/**
 * OBJ material
 * 
 * This class stores information about OBJ material from MTL file
 */
public class OBJMaterial
{
    public String name;

    public float r = 1F;
    public float g = 1F;
    public float b = 1F;
    public float alpha = 1F;
    public boolean hasAlpha;

    public boolean useTexture;
    public boolean linear = false;
    public Link texture;

    public OBJMaterial(String name)
    {
        this.name = name;
    }
}