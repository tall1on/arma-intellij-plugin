package com.kaylerrenslow.armaplugin.settings;

import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.ColoredTreeCellRenderer;
import com.intellij.ui.TitledSeparator;
import com.intellij.ui.treeStructure.Tree;
import com.kaylerrenslow.armaplugin.ArmaAddonsProjectConfig;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.tree.DefaultMutableTreeNode;
import java.awt.BorderLayout;
import java.util.ResourceBundle;

/**
 * @author Kayler
 * @since 11/05/2017
 */
public class ArmaAddonsSettingsForm {
	private JPanel panelRoot;
	private TextFieldWithBrowseButton tfWithBrowseReferenceDirectory;
	private Tree treeAddonsRoots;
	private ResourceBundle bundle;
	private DefaultMutableTreeNode treeAddonsRoots_rootNode;

	public ArmaAddonsSettingsForm() {
		// Plain Swing construction (previously an IntelliJ GUI Designer .form;
		// forms instrumentation is no longer supported by the Gradle build).
		bundle = ResourceBundle.getBundle("com.kaylerrenslow.armaplugin.ProjectSettingsBundle");

		panelRoot = new JPanel(new BorderLayout());
		tfWithBrowseReferenceDirectory = new TextFieldWithBrowseButton(new JTextField(40));

		treeAddonsRoots_rootNode = new RootTreeNode();
		treeAddonsRoots = new Tree(treeAddonsRoots_rootNode);
		treeAddonsRoots.setCellRenderer(new MyColoredTreeCellRenderer());
		treeAddonsRoots.setHoldSize(true);
		treeAddonsRoots.addTreeSelectionListener(e -> {
			System.out.println("ArmaAddonsSettingsForm.createUIComponents e=" + e);
		});

		tfWithBrowseReferenceDirectory.setToolTipText(bundle.getString("reference-directory-tooltip"));

		JPanel topRow = new JPanel();
		topRow.add(new JLabel(bundle.getString("reference-directory")));
		topRow.add(tfWithBrowseReferenceDirectory);

		JPanel north = new JPanel();
		north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
		north.add(new TitledSeparator(bundle.getString("project-settings-form-title")));
		north.add(topRow);
		panelRoot.add(north, BorderLayout.NORTH);

		JPanel center = new JPanel(new BorderLayout());
		center.add(new TitledSeparator(bundle.getString("addons-roots-config")), BorderLayout.NORTH);
		center.add(new JScrollPane(treeAddonsRoots), BorderLayout.CENTER);
		panelRoot.add(center, BorderLayout.CENTER);
	}

	@NotNull
	public JComponent getPanelRoot() {
		return panelRoot;
	}

	/**
	 * Sets the UI to represent the given config. If the config is null, it will clear every field.
	 * The provided config will also not be mutated within the form.
	 *
	 * @param config the config to use, or null to clear the UI
	 */
	public void setTo(@Nullable ArmaAddonsProjectConfig config) {
		treeAddonsRoots_rootNode.removeAllChildren();
		tfWithBrowseReferenceDirectory.setText("");
		if (config == null) {
			return;
		}
		tfWithBrowseReferenceDirectory.setText(config.getAddonsReferenceDirectory());

		int i = 0;
		for (String addonRoot : config.getAddonsRoots()) {
//			ArmaAddonRootTreeNode node = new ArmaAddonRootTreeNode(addonRoot);
//			treeAddonsRoots_rootNode.insert(node, i);
//			i++;
		}
	}

	private class ArmaAddonTreeNode extends DefaultMutableTreeNode {

	}

	private class ArmaAddonRootTreeNode extends DefaultMutableTreeNode {

	}

	private class RootTreeNode extends DefaultMutableTreeNode {

		public RootTreeNode() {
			super(bundle.getString("addon-roots"), true);
		}
	}


	private abstract class TreeNodeValue {
		@Nullable
		public Icon getIcon() {
			return null;
		}
	}

	private class MyColoredTreeCellRenderer extends ColoredTreeCellRenderer {
		@Override
		public void customizeCellRenderer(@NotNull JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean hasFocus) {
			if (value instanceof TreeNodeValue) {
				TreeNodeValue treeNodeValue = ((TreeNodeValue) value);
				setIcon(treeNodeValue.getIcon());
			}
		}
	}
}
