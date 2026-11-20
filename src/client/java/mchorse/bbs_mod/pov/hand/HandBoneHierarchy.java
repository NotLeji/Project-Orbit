package mchorse.bbs_mod.pov.hand;

import mchorse.bbs_mod.cubic.IBoneHierarchy;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.pov.data.HandBoneUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Filtered {@link IBoneHierarchy} exposing only first-person main and offhand arm subtrees.
 */
public class HandBoneHierarchy implements IBoneHierarchy
{
    private final IBoneHierarchy delegate;
    private final String mainBone;
    private final String offhandBone;
    private final List<String> roots = new ArrayList<>();
    private final Set<String> allowed = new LinkedHashSet<>();


    /**
     * Wraps {@code delegate} filtering to {@code form}'s resolved main and offhand bones.
     */
    public static IBoneHierarchy wrap(IBoneHierarchy delegate, Form form)
    {
        if (delegate == null)
        {
            return null;
        }

        return new HandBoneHierarchy(
            delegate,
            HandBoneUtils.resolveMainBone(form),
            HandBoneUtils.resolveOffhandBone(form)
        );
    }


    public HandBoneHierarchy(IBoneHierarchy delegate, String mainBone, String offhandBone)
    {
        this.delegate = delegate;
        this.mainBone = mainBone == null ? HandBoneUtils.DEFAULT_MAIN_BONE : mainBone;
        this.offhandBone = offhandBone == null ? HandBoneUtils.DEFAULT_OFFHAND_BONE : offhandBone;

        List<String> all = delegate == null ? Collections.emptyList() : delegate.getGroupKeysInHierarchyOrder();

        if (all.contains(this.mainBone))
        {
            this.roots.add(this.mainBone);
            this.collectSubtree(this.mainBone);
        }

        if (!this.offhandBone.equals(this.mainBone) && all.contains(this.offhandBone))
        {
            this.roots.add(this.offhandBone);
            this.collectSubtree(this.offhandBone);
        }
    }


    private void collectSubtree(String root)
    {
        this.allowed.add(root);

        for (String child : this.delegate.getAllChildrenKeys(root))
        {
            this.allowed.add(child);
        }
    }


    public boolean isHandBone(String bone)
    {
        return bone != null && this.allowed.contains(bone);
    }


    @Override
    public Collection<String> getRootGroupKeys()
    {
        return Collections.unmodifiableList(this.roots);
    }


    @Override
    public Collection<String> getDirectChildrenKeys(String key)
    {
        if (this.delegate == null || !this.allowed.contains(key))
        {
            return Collections.emptyList();
        }

        List<String> children = new ArrayList<>();

        for (String child : this.delegate.getDirectChildrenKeys(key))
        {
            if (this.allowed.contains(child))
            {
                children.add(child);
            }
        }

        return children;
    }


    @Override
    public String getParentGroupKey(String key)
    {
        if (this.delegate == null || !this.allowed.contains(key))
        {
            return null;
        }

        if (key.equals(this.mainBone) || key.equals(this.offhandBone))
        {
            return null;
        }

        String parent = this.delegate.getParentGroupKey(key);

        return parent != null && this.allowed.contains(parent) ? parent : null;
    }
}
