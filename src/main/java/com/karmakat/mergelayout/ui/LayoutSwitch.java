package com.karmakat.mergelayout.ui;

import com.intellij.diff.DiffManagerEx;
import com.intellij.diff.merge.MergeContext;
import com.intellij.diff.merge.MergeTool;
import com.intellij.diff.merge.TextMergeRequest;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.actionSystem.ActionUpdateThread;
import com.intellij.openapi.actionSystem.AnActionEvent;
import com.intellij.openapi.actionSystem.ToggleAction;
import com.intellij.openapi.project.DumbAware;
import com.intellij.openapi.ui.MessageDialogBuilder;
import com.karmakat.mergelayout.MergeLayoutBundle;
import com.karmakat.mergelayout.StackedMergeTool;
import com.karmakat.mergelayout.platform.MergeReopener;
import com.karmakat.mergelayout.settings.MergeLayoutSettings;
import org.jetbrains.annotations.NotNull;

import javax.swing.JComponent;
import java.util.function.Supplier;

/**
 * The layout button, identical in our viewer and in the native one: pressed = stacked layout. Clicking it reopens the
 * merge in the other layout without closing the window; the choice is remembered for the next merges.
 */
public final class LayoutSwitch extends ToggleAction implements DumbAware {
    private final MergeContext context;
    private final TextMergeRequest request;
    private final Supplier<JComponent> parent;

    public LayoutSwitch(@NotNull MergeContext context, @NotNull TextMergeRequest request, @NotNull Supplier<JComponent> parent) {
        super(MergeLayoutBundle.message("action.layoutswitch"), MergeLayoutBundle.message("action.layoutswitch.description"),
              AllIcons.Actions.SplitHorizontally);
        this.context = context;
        this.request = request;
        this.parent = parent;
    }

    @Override
    public @NotNull ActionUpdateThread getActionUpdateThread() {
        return ActionUpdateThread.EDT;
    }

    @Override
    public boolean isSelected(@NotNull AnActionEvent e) {
        return MergeLayoutSettings.getInstance().getLayout() == MergeLayoutSettings.Layout.STACKED;
    }

    @Override
    public void setSelected(@NotNull AnActionEvent e, boolean state) {
        MergeLayoutSettings settings = MergeLayoutSettings.getInstance();
        MergeLayoutSettings.Layout target = state ? MergeLayoutSettings.Layout.STACKED : MergeLayoutSettings.Layout.COLUMNS;
        if (settings.getLayout() == target) return;
        if (!MergeReopener.canReopen(context)) {
            settings.setLayout(target); // unknown host: applies to the next merge
            return;
        }
        if (resultWasEdited() && !MessageDialogBuilder
                .yesNo(MergeLayoutBundle.message("dialog.layout.title"), MergeLayoutBundle.message("dialog.layout.message"))
                .yesText(MergeLayoutBundle.message("dialog.layout.yes"))
                .noText(MergeLayoutBundle.message("dialog.continue"))
                .ask(parent.get())) {
            return;
        }
        settings.setLayout(target);
        for (MergeTool tool : DiffManagerEx.getInstance().getMergeTools()) {
            if (tool instanceof StackedMergeTool) { // our tool shows either layout, according to the setting
                MergeReopener.reopen(context, tool);
                return;
            }
        }
    }

    /** The new viewer starts from the base version, so an edited Result would be lost. */
    private boolean resultWasEdited() {
        String base = request.getContents().get(1).getDocument().getText();
        return !request.getOutputContent().getDocument().getText().equals(base);
    }
}
