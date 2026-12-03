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
    private javax.swing.JComboBox<MergeLayoutSettings.ChipStyle> chipStyle;
    private javax.swing.JSpinner chipLength;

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
        chipStyle = new javax.swing.JComboBox<>(MergeLayoutSettings.ChipStyle.values());
        chipStyle.setRenderer(new javax.swing.DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(javax.swing.JList<?> list, Object value, int index, boolean sel, boolean focus) {
                String key = "settings.chipstyle." + ((MergeLayoutSettings.ChipStyle) value).name().toLowerCase(java.util.Locale.ROOT);
                return super.getListCellRendererComponent(list, MergeLayoutBundle.message(key), index, sel, focus);
            }
        });
        chipLength = new javax.swing.JSpinner(new javax.swing.SpinnerNumberModel(15, 4, 80, 1));
        reset();
        return FormBuilder.createFormBuilder()
                .addComponent(stacked)
                .addComponent(columns)
                .addComponent(targeted)
                .addLabeledComponent(MergeLayoutBundle.message("settings.chipstyle.label"), chipStyle)
                .addLabeledComponent(MergeLayoutBundle.message("settings.chipstyle.length"), chipLength)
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
                                    || topMode() != MergeLayoutSettings.getInstance().getTopMode()
                                    || chipStyle.getSelectedItem() != MergeLayoutSettings.getInstance().getChipStyle()
                                    || (int) chipLength.getValue() != MergeLayoutSettings.getInstance().getChipNameLength());
    }

    @Override
    public void apply() {
        MergeLayoutSettings.getInstance().setLayout(selected());
        MergeLayoutSettings.getInstance().setTopMode(topMode());
        MergeLayoutSettings.getInstance().setChipStyle((MergeLayoutSettings.ChipStyle) chipStyle.getSelectedItem());
        MergeLayoutSettings.getInstance().setChipNameLength((int) chipLength.getValue());
    }

    @Override
    public void reset() {
        if (stacked == null) return;
        boolean isStacked = MergeLayoutSettings.getInstance().getLayout() == MergeLayoutSettings.Layout.STACKED;
        stacked.setSelected(isStacked);
        columns.setSelected(!isStacked);
        targeted.setSelected(MergeLayoutSettings.getInstance().getTopMode() == MergeLayoutSettings.TopMode.TARGETED);
        chipStyle.setSelectedItem(MergeLayoutSettings.getInstance().getChipStyle());
        chipLength.setValue(MergeLayoutSettings.getInstance().getChipNameLength());
    }

    @Override
    public void disposeUIResources() {
        stacked = null;
        columns = null;
        targeted = null;
        chipStyle = null;
        chipLength = null;
    }
}
