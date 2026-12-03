package com.karmakat.mergelayout.settings;

import com.intellij.openapi.options.Configurable;
import com.intellij.openapi.util.NlsContexts;
import com.intellij.ui.components.JBRadioButton;
import com.intellij.util.ui.FormBuilder;
import com.karmakat.mergelayout.MergeLayoutBundle;
import org.jetbrains.annotations.Nls;
import org.jetbrains.annotations.Nullable;

import javax.swing.ButtonGroup;
import javax.swing.JComponent;

/** Settings | Tools | Merge Layout. */
public final class MergeLayoutConfigurable implements Configurable {
    private JBRadioButton stacked;
    private JBRadioButton columns;
    private com.intellij.ui.components.JBCheckBox targeted;

    @Override
    public @Nls String getDisplayName() {
        return MergeLayoutBundle.message("configurable.name");
    }

    @Override
    public @Nullable JComponent createComponent() {
        stacked = new JBRadioButton(MergeLayoutBundle.message("settings.layout.stacked"));
        columns = new JBRadioButton(MergeLayoutBundle.message("settings.layout.columns"));
        ButtonGroup group = new ButtonGroup();
        group.add(stacked);
        group.add(columns);
        targeted = new com.intellij.ui.components.JBCheckBox(MergeLayoutBundle.message("settings.topmode.targeted"));
        reset();
        return FormBuilder.createFormBuilder()
                .addComponent(stacked)
                .addComponent(columns)
                .addComponent(targeted)
                .addComponentFillVertically(new javax.swing.JPanel(), 0)
                .getPanel();
    }

    private MergeLayoutSettings.Layout selected() {
        return stacked.isSelected() ? MergeLayoutSettings.Layout.STACKED : MergeLayoutSettings.Layout.COLUMNS;
    }

    private MergeLayoutSettings.TopMode topMode() {
        return targeted.isSelected() ? MergeLayoutSettings.TopMode.TARGETED : MergeLayoutSettings.TopMode.FULL_FILE;
    }

    @Override
    public boolean isModified() {
        return stacked != null && (selected() != MergeLayoutSettings.getInstance().getLayout()
                                    || topMode() != MergeLayoutSettings.getInstance().getTopMode());
    }

    @Override
    public void apply() {
        MergeLayoutSettings.getInstance().setLayout(selected());
        MergeLayoutSettings.getInstance().setTopMode(topMode());
    }

    @Override
    public void reset() {
        if (stacked == null) return;
        boolean isStacked = MergeLayoutSettings.getInstance().getLayout() == MergeLayoutSettings.Layout.STACKED;
        stacked.setSelected(isStacked);
        columns.setSelected(!isStacked);
        targeted.setSelected(MergeLayoutSettings.getInstance().getTopMode() == MergeLayoutSettings.TopMode.TARGETED);
    }

    @Override
    public void disposeUIResources() {
        stacked = null;
        columns = null;
        targeted = null;
    }
}
