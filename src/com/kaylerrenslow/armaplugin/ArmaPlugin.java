package com.kaylerrenslow.armaplugin;

import com.intellij.openapi.module.Module;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.vfs.VirtualFile;
import com.kaylerrenslow.armaplugin.lang.sqf.SQFStatic;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ResourceBundle;

/**
 * Utility methods and static fields for the Arma Intellij Plugin
 *
 * @author Kayler
 * @since 05/18/2017
 */
public class ArmaPlugin {
	/**
	 * Get the ResourceBundle for the plugin
	 *
	 * @see SQFStatic#getSQFBundle()
	 * @see com.kaylerrenslow.armaplugin.lang.header.HeaderStatic#getHeaderBundle()
	 */
	@NotNull
	public static ResourceBundle getPluginBundle() {
		return ResourceBundle.getBundle("com.kaylerrenslow.armaplugin.PluginBundle");
	}

	/**
	 * @return the path to Arma IntelliJ Plugin's temp directory for the given module,
	 * or null if the .iml directory couldn't be located
	 */
	@Nullable
	public static String getPathToTempDirectory(@NotNull Module module) {
		final String tempFolder = "/armaplugin-temp";

		//find a place to save parse data
		// Module.getModuleFile() is internal API; use the first content root
		// (the module directory) instead.
		VirtualFile[] contentRoots = ModuleRootManager.getInstance(module).getContentRoots();
		VirtualFile imlDir = contentRoots.length > 0 ? contentRoots[0] : null;
		if (imlDir == null) {
			String projectBasePath = module.getProject().getBasePath();
			if (projectBasePath == null) {
				return null;
			}
			return projectBasePath + tempFolder;
		}
		return imlDir.getPath() + tempFolder;
	}
}
