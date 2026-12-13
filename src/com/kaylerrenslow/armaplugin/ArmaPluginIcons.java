package com.kaylerrenslow.armaplugin;

import com.intellij.openapi.util.IconLoader;

import javax.swing.*;

/**
 * @author Kayler
 * @since 01/01/2016
 */
public class ArmaPluginIcons {

	public static final Icon ICON_ARMA3_FILE = IconLoader.getIcon(path("icons/plugin.png"), ArmaPluginIcons.class);

	public static final Icon ICON_SQF = IconLoader.getIcon(path("icons/sqf.png"), ArmaPluginIcons.class);
	public static final Icon ICON_SQF_COMMAND = IconLoader.getIcon(path("icons/command.png"), ArmaPluginIcons.class);
	public static final Icon ICON_SQF_VARIABLE = IconLoader.getIcon(path("icons/variable.png"), ArmaPluginIcons.class);
	public static final Icon ICON_SQF_MAGIC_VARIABLE = IconLoader.getIcon(path("icons/magic_variable.png"), ArmaPluginIcons.class);
	public static final Icon ICON_SQF_FUNCTION = IconLoader.getIcon(path("icons/function.png"), ArmaPluginIcons.class);

	public static final Icon ICON_HEADER = IconLoader.getIcon(path("icons/header.png"), ArmaPluginIcons.class);

	public static final Icon ICON_DIALOG_ERROR = IconLoader.getIcon(path("icons/dialogError.png"), ArmaPluginIcons.class);
	public static final Icon ICON_DIALOG_GOOD = IconLoader.getIcon(path("icons/dialogGood.png"), ArmaPluginIcons.class);

	private static String path(String p) {
		return "/com/kaylerrenslow/armaplugin/" + p;
	}
}
