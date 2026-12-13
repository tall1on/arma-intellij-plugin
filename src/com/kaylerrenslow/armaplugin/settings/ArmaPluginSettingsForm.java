package com.kaylerrenslow.armaplugin.settings;

import com.intellij.openapi.ui.DialogWrapper;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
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
			fc.showDialog(panelRoot, getBundle().getString("ApplicationSettings.ArmaToolsConfig.select"));
			File file = fc.getSelectedFile();

			if (file == null) {
				return;
			}
			tfArmaToolsDir.setText(file.getAbsolutePath());
		});
		btnTestDir = new JButton(getBundle().getString("ApplicationSettings.ArmaToolsConfig.test"));
		btnTestDir.setToolTipText(getBundle().getString("ApplicationSettings.ArmaToolsConfig.test-tooltip"));

		btnTestDir.addActionListener(e -> {
			boolean validAToolsDirectory = false;
			if (tfArmaToolsDir.getText() != null) {
				validAToolsDirectory = ArmaTools.isValidA3ToolsDirectory(new File(tfArmaToolsDir.getText()));
			}
			new ArmaToolsDirOkDialog(validAToolsDirectory).show();

		});

		JPanel row = new JPanel();
		row.add(new JLabel(getBundle().getString("ApplicationSettings.ArmaToolsConfig.current-directory")));
		row.add(panelForTfArmaToolsDir);
		row.add(btnTestDir);
		panelRoot.add(row, BorderLayout.NORTH);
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
			setTitle(b.getString("Misc.aip-notification"));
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
							validArmaToolsDirectory ? b.getString("ApplicationSettings.ArmaToolsConfig.directory-is-valid")
									: b.getString("ApplicationSettings.ArmaToolsConfig.directory-is-not-valid")
					)

			);
			return root;
		}
	}
}
