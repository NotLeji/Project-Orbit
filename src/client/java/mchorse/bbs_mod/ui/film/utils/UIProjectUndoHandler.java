package mchorse.bbs_mod.ui.film.utils;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Project;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.mcp.tools.McpToolHelpers;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.settings.values.base.BaseValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.ui.film.UIProjectPanel;
import mchorse.bbs_mod.ui.film.utils.undo.ValueChangeUndo;
import mchorse.bbs_mod.ui.forms.editors.UIFormUndoHandler;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.undo.CompoundUndo;
import mchorse.bbs_mod.utils.undo.IUndo;
import mchorse.bbs_mod.vfx.destruction.DestructionCapture;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public class UIProjectUndoHandler extends UIFormUndoHandler
{
    private static final long MCP_TASK_IDLE_MS = 4000L;

    private Timer actionsTimer = new Timer(100);
    private Set<BaseValue> syncData = new HashSet<>();

    private MapType mcpBeforeData;
    private MapType mcpUiBefore;
    private boolean mcpTaskExplicit;
    private long mcpLastMutationMs;
    private List<Form> capturedFormsBefore;


    /**
     * Build a single unmergeable undo entry covering every changed top-level child of {@code film}
     * between {@code beforeData} and its current state.
     */
    public static IUndo<ValueGroup> buildFilmDiffUndo(ValueGroup film, MapType beforeData, MapType uiBefore, MapType uiAfter)
    {
        if (film == null || beforeData == null)
        {
            return null;
        }

        List<ValueChangeUndo> changes = new ArrayList<>();

        for (BaseValue child : film.getAll())
        {
            BaseType oldChild = beforeData.get(child.getId());
            BaseType newChild = child.toData();

            if (oldChild != null && !Objects.equals(oldChild, newChild))
            {
                ValueChangeUndo undo = new ValueChangeUndo(child.getPath(), oldChild, newChild);

                undo.cacheBefore(uiBefore);
                undo.uiAfter = uiAfter;
                changes.add(undo);
            }
        }

        if (changes.isEmpty())
        {
            return null;
        }

        if (changes.size() == 1)
        {
            return changes.get(0).noMerging();
        }

        return new CompoundUndo<>(changes.toArray(new IUndo[0])).noMerging();
    }


    public UIProjectUndoHandler(UIProjectPanel panel)
    {
        super(panel);
    }


    private Project getPanelFilm()
    {
        return this.uiElement instanceof UIProjectPanel panel ? panel.getData() : null;
    }


    public void beginMcpTask()
    {
        this.beginMcpTask(this.getPanelFilm());
    }


    public void beginMcpTask(Project film)
    {
        this.sealMcpTaskUndo(film);
        this.mcpTaskExplicit = true;
        this.mcpLastMutationMs = this.currentTimeMs();

        if (film != null)
        {
            this.captureMcpBefore(film);
        }
    }


    public void endMcpTask()
    {
        this.endMcpTask(this.getPanelFilm());
    }


    public void endMcpTask(Project film)
    {
        this.mcpTaskExplicit = false;
        this.sealMcpTaskUndo(film);
    }


    public boolean sealMcpTaskUndo()
    {
        return this.sealMcpTaskUndo(this.getPanelFilm());
    }


    public boolean sealMcpTaskUndo(Project film)
    {
        if (this.mcpBeforeData == null)
        {
            return false;
        }

        MapType before = this.mcpBeforeData;
        MapType uiBefore = this.mcpUiBefore;

        this.mcpBeforeData = null;
        this.mcpUiBefore = null;

        if (film == null)
        {
            return false;
        }

        MapType uiAfter = this.uiElement != null && this.uiElement.getRoot() != null
            ? this.uiElement.getRoot().collectAllUndoData()
            : null;
        IUndo<ValueGroup> undo = buildFilmDiffUndo(film, before, uiBefore, uiAfter);

        if (undo == null)
        {
            return false;
        }

        this.undoManager.pushUndo(undo);
        this.undoManager.markLastUndoNoMerging();

        return true;
    }


    protected long currentTimeMs()
    {
        return System.currentTimeMillis();
    }


    private void captureMcpBefore(Project film)
    {
        if (this.mcpBeforeData == null && film != null)
        {
            this.mcpBeforeData = film.toData().asMap();
            this.mcpUiBefore = this.uiElement != null && this.uiElement.getRoot() != null
                ? this.uiElement.getRoot().collectAllUndoData()
                : null;
        }
    }


    @Override
    public void handlePreValues(BaseValue baseValue, int flag)
    {
        this.handlePreValuesForFilm(this.getPanelFilm(), baseValue, flag);
    }


    public void handlePreValuesForFilm(Project film, BaseValue baseValue, int flag)
    {
        /* time_spent_active is a passive counter updated every second; it should not
         * pollute undo history with dozens of entries per minute */
        if (baseValue.getPath().getLast().equals("time_spent_active"))
        {
            return;
        }

        /* Opening and closing a category of the replay list is a way of looking at the film, not a
         * change to it; it is saved with the film all the same, but Ctrl+Z has nothing to say to it. */
        if (baseValue.getPath().getLast().equals("expanded") && (baseValue.getPath().strings.contains("character_categories") || baseValue.getPath().strings.contains("replay_categories")))
        {
            return;
        }

        if (McpToolHelpers.isMcpMutationActive())
        {
            long now = this.currentTimeMs();

            if (this.mcpBeforeData != null && !this.mcpTaskExplicit
                && now - this.mcpLastMutationMs >= MCP_TASK_IDLE_MS)
            {
                this.sealMcpTaskUndo(film);
            }

            if (!this.cachedValues.isEmpty())
            {
                super.submitUndo(true);
            }

            this.captureMcpBefore(film);
            this.mcpLastMutationMs = now;

            return;
        }

        if (this.mcpBeforeData != null && !this.mcpTaskExplicit)
        {
            this.sealMcpTaskUndo(film);
        }

        super.handlePreValues(baseValue, flag);
    }


    @Override
    public void submitUndo(boolean force)
    {
        if (force && this.mcpBeforeData != null)
        {
            this.mcpTaskExplicit = false;
            this.sealMcpTaskUndo();
        }

        super.submitUndo(force);
    }


    /**
     * Collects {@code value} if synced, or descends into groups (such as root {@link mchorse.bbs_mod.film.Project})
     * when {@code reduceUndoRedundancy} collapsed child edits into an unsynced container.
     */
    public static boolean collectSyncedTargets(BaseValue value, Set<BaseValue> out)
    {
        if (value == null)
        {
            return false;
        }

        if (value.isSynced())
        {
            out.add(value);

            return true;
        }

        boolean added = false;

        if (value instanceof BaseValueGroup group)
        {
            for (BaseValue child : group.getAll())
            {
                if (collectSyncedTargets(child, out))
                {
                    added = true;
                }
            }
        }

        return added;
    }


    /** Snapshot captured VFX forms before an undo/redo step mutates the film. */
    public void snapshotCapturedForms(Project film)
    {
        this.capturedFormsBefore = film == null ? null : DestructionCapture.collectCapturedForms(film);
    }


    @Override
    protected void onUndoApplied(List<BaseValue> applied, boolean redo)
    {
        boolean refreshFilmEditors = false;

        for (BaseValue value : applied)
        {
            if (collectSyncedTargets(value, this.syncData))
            {
                this.actionsTimer.mark();
            }

            String id = value.getId();

            if ("characters".equals(id) || "replays".equals(id) || "camera".equals(id) || "character_categories".equals(id) || "replay_categories".equals(id))
            {
                refreshFilmEditors = true;
            }
        }

        if (this.uiElement instanceof UIProjectPanel panel && panel.getData() != null)
        {
            Project film = panel.getData();

            if (this.capturedFormsBefore != null)
            {
                List<Form> before = this.capturedFormsBefore;
                List<Form> after = DestructionCapture.collectCapturedForms(film);
                DestructionCapture.CaptureDiff diff = DestructionCapture.diffCapturedForms(before, after);

                this.capturedFormsBefore = null;

                for (Form form : diff.toRestore())
                {
                    DestructionCapture.restoreFormBlocks(form);
                }

                for (Form form : diff.toRecut())
                {
                    DestructionCapture.recutFormBlocks(form);
                }
            }

            if (refreshFilmEditors)
            {
                panel.syncEditorsFromFilm(film, false);
            }
        }
    }


    @Override
    protected void handleValue(BaseValue value)
    {
        super.handleValue(value);

        /* The value itself declares whether the server's copy needs it (Film marks the replays
         * subtree) — this used to be a hand-written list of path endings that kept falling
         * behind the data model, silently keeping new channels off the server. */
        if (collectSyncedTargets(value, this.syncData))
        {
            /* TODO: Variant A for the lazy-channel desync — if 'value' is a keyframe
             * inside a channel, promote it to its parent KeyframeChannel here so the
             * sync sends the whole channel ('properties/<key>') instead of an indexed
             * keyframe path ('properties/<key>/0'). A channel created client-side by
             * FormProperties.getOrCreate during UI building (UIReplaysEditor
             * .collectFormPropertySheets) is never synced, so the server lacks it and
             * the indexed path can't be resolved. Currently handled reactively by the
             * full-film resync request (ServerNetwork.requestFilmResync). */
            this.actionsTimer.mark();
        }
    }

    public void flushSyncData()
    {
        if (this.syncData.isEmpty() || ((UIProjectPanel) this.uiElement).getData() == null)
        {
            return;
        }

        String filmId = ((UIProjectPanel) this.uiElement).getData().getId();

        for (BaseValue syncData : this.syncData)
        {
            ClientNetwork.sendSyncData(filmId, syncData);
        }

        this.syncData.clear();
    }


    @Override
    protected void handleTimers()
    {
        super.handleTimers();

        if (this.mcpBeforeData != null && !this.mcpTaskExplicit
            && this.currentTimeMs() - this.mcpLastMutationMs >= MCP_TASK_IDLE_MS)
        {
            this.sealMcpTaskUndo();
        }

        if (this.actionsTimer.checkReset())
        {
            this.flushSyncData();
        }
    }
}