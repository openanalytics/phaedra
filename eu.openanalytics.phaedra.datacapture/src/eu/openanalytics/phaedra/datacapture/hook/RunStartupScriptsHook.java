package eu.openanalytics.phaedra.datacapture.hook;

import java.util.HashMap;
import java.util.List;

import javax.script.ScriptException;

import eu.openanalytics.phaedra.base.hook.IHook;
import eu.openanalytics.phaedra.base.hook.IHookArguments;
import eu.openanalytics.phaedra.base.hook.PreHookException;
import eu.openanalytics.phaedra.base.scripting.api.ScriptService;
import eu.openanalytics.phaedra.base.util.misc.EclipseLog;
import eu.openanalytics.phaedra.datacapture.Activator;
import eu.openanalytics.phaedra.datacapture.DataCaptureService;

public class RunStartupScriptsHook implements IHook {

	@Override
	public void pre(IHookArguments args) throws PreHookException {
		// Do nothing.
	}

	@Override
	public void post(IHookArguments args) {
		if (!DataCaptureService.getInstance().isServerEnabled()) return;
		
		try {
			List<String> scripts = ScriptService.getInstance().getCatalog().getAvailableScripts("startup");
			for (String script: scripts) {
				try {
					ScriptService.getInstance().getCatalog().run(script, new HashMap<>(), true);
				} catch (ScriptException se) {
					EclipseLog.error("Failed to run startup script " + script, se, Activator.PLUGIN_ID);
				}
			}
		} catch (Exception e) {
			EclipseLog.error("Failed list startup scripts", e, Activator.PLUGIN_ID);
		}
	}

}
