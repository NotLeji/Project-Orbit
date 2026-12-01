package mchorse.bbs_mod.ui.framework.elements.input.items;

import mchorse.bbs_mod.ui.forms.FormGridLayout;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.cells.CellState;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Headless verification that an embedded {@link UIItemGrid} updates its height when
 * {@link UIItemGrid#isExpanded()} or {@link UIItemGrid#contentSize()} changes without
 * changing width, cell size, or item count.
 */
public class UIItemGridCollapseTest
{
    public static void main(String[] args)
    {
        TestGrid grid = new TestGrid(Arrays.asList("a", "b", "c", "d", "e", "f"));

        grid.embedded();
        grid.area.set(0, 0, 300, 0);
        grid.relayout();

        int expandedHeight = grid.getLayout().getContentHeight(true);

        if (grid.getFlex().h.offset != expandedHeight || expandedHeight <= FormGridLayout.HEADER)
        {
            throw new AssertionError("Expected expanded height " + expandedHeight + ", got " + grid.getFlex().h.offset);
        }

        grid.expanded = false;
        grid.relayout();

        if (grid.getFlex().h.offset != FormGridLayout.HEADER)
        {
            throw new AssertionError("Expected collapsed height " + FormGridLayout.HEADER + ", got " + grid.getFlex().h.offset);
        }

        grid.expanded = true;
        grid.relayout();

        if (grid.getFlex().h.offset != expandedHeight)
        {
            throw new AssertionError("Expected re-expanded height " + expandedHeight + ", got " + grid.getFlex().h.offset);
        }

        TestGrid emptyGrid = new TestGrid(Collections.emptyList());

        emptyGrid.embedded();
        emptyGrid.area.set(0, 0, 300, 0);
        emptyGrid.relayout();

        if (emptyGrid.getFlex().h.offset != FormGridLayout.HEADER)
        {
            throw new AssertionError("Expected empty header height " + FormGridLayout.HEADER + ", got " + emptyGrid.getFlex().h.offset);
        }

        emptyGrid.hiddenBySearch = true;
        emptyGrid.relayout();

        if (emptyGrid.getFlex().h.offset != 0)
        {
            throw new AssertionError("Expected hidden-by-search height 0, got " + emptyGrid.getFlex().h.offset);
        }

        System.out.println("UIItemGridCollapseTest PASSED");
    }


    private static class TestGrid extends UIItemGrid<String>
    {
        private final List<String> items;
        private boolean expanded = true;
        private boolean hiddenBySearch;


        private TestGrid(List<String> items)
        {
            super(null, new FormGridLayout());

            this.items = items;
        }


        @Override
        protected List<String> visible()
        {
            return this.items;
        }


        @Override
        protected boolean isExpanded()
        {
            return this.expanded;
        }


        @Override
        protected int contentSize()
        {
            return this.hiddenBySearch ? 0 : super.contentSize();
        }


        @Override
        protected void renderCell(UIContext context, String item, int x, int y, int w, int h, CellState state)
        {}
    }
}
