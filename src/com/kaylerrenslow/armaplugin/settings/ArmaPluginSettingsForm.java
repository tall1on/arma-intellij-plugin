package com.kaylerrenslow.armaplugin.settings;

import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.ui.TitledSeparator;
import com.kaylerrenslow.armaplugin.ArmaPluginIcons;
import com.kaylerrenslow.armaplugin.ArmaTools;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.BorderLayout;
import java.io.File;
import java.util.ResourceBundle;

/**
 * @author Kayler
 * @since 10/24/2017
 */
public class ArmaPluginSettingsForm {
	private JPanel panelRoot;
	private JButton btnTestDir;
	private JPanel panelForTfArmaToolsDir;
	private JTextField tfArmaToolsDir;

	public ArmaPluginSettingsForm() {
		// Plain Swing construction (previously an IntelliJ GUI Designer .form;
		// forms instrumentation is no longer supported by the Gradle build).
		panelRoot = new JPanel(new BorderLayout());
		tfArmaToolsDir = new JTextField(40);
		panelForTfArmaToolsDir = new TextFieldWithBrowseButton(tfArmaToolsDir, e -> {
			JFileChooser fc = new JFileChooser();
			fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
			fc.showDialog(panelRoot, getBundle().getString("ArmaToolsConfig.select"));
			File file = fc.getSelectedFile();

			if (file == null) {
				return;
			}
			tfArmaToolsDir.setText(file.getAbsolutePath());
		});
		btnTestDir = new JButton(getBundle().getString("ArmaToolsConfig.test"));
		btnTestDir.setToolTipText(getBundle().getString("ArmaToolsConfig.test-tooltip"));

		btnTestDir.addActionListener(e -> {
			boolean validAToolsDirectory = false;
			if (tfArmaToolsDir.getText() != null) {
				validAToolsDirectory = ArmaTools.isValidA3ToolsDirectory(new File(tfArmaToolsDir.getText()));
			}
			new ArmaToolsDirOkDialog(validAToolsDirectory).show();

		});

		JPanel row = new JPanel();
		row.add(new JLabel(getBundle().getString("ArmaToolsConfig.current-directory")));
		row.add(panelForTfArmaToolsDir);
		row.add(btnTestDir);

		JPanel north = new JPanel();
		north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
		north.add(new TitledSeparator(getBundle().getString("ArmaToolsConfig.title")));
		north.add(row);
		panelRoot.add(north, BorderLayout.NORTH);
	}

	@NotNull
	public JPanel getPanelRoot() {
		return panelRoot;
	}

	@NotNull
	public String getArmaToolsDirectoryPath() {
		return tfArmaToolsDir.getText() == null ? "" : tfArmaToolsDir.getText();
	}

	public void initArma3ToolsDirectory(@NotNull String path) {
		tfArmaToolsDir.setText(path);
	}

	private ResourceBundle getBundle() {
		return ResourceBundle.getBundle("com.kaylerrenslow.armaplugin.ApplicationSettingsBundle");
	}

	private class ArmaToolsDirOkDialog extends DialogWrapper {

		private final boolean validArmaToolsDirectory;
		private final ResourceBundle b = getBundle();

		public ArmaToolsDirOkDialog(boolean validArmaToolsDirectory) {
			super(false);
			this.validArmaToolsDirectory = validArmaToolsDirectory;

			init();
			setTitle(ResourceBundle.getBundle("com.kaylerrenslow.armaplugin.PluginBundle").getString("Misc.aip-notification"));
		}

		@Nullable
		@Override
		protected JComponent createCenterPanel() {
			JPanel root = new JPanel();
			root.add(new JLabel(
					validArmaToolsDirectory ?
									ArmaPluginIcons.ICON_DIALOG_GOOD :
									ArmaPluginIcons.ICON_DIALOG_ERROR
					)
			);
			root.add(
					new JLabel(
							validArmaToolsDirectory ? b.getString("ArmaToolsConfig.directory-is-valid")
									: b.getString("ArmaToolsConfig.directory-is-not-valid")
					)

			);
			return root;
		}
	}
}
