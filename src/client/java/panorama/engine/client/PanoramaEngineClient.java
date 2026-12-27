package panorama.engine.client;

import java.awt.GraphicsEnvironment;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import panorama.engine.PanoramaEngine;

public class PanoramaEngineClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Minecraft marks the JVM as headless on the client; the upload dialog needs a real
		// AWT toolkit, so clear that flag before AWT is initialised.
		String before = System.getProperty("java.awt.headless");
		System.setProperty("java.awt.headless", "false");
		PanoramaEngine.LOGGER.info("AWT headless flag: before={}, isHeadless={}", before, GraphicsEnvironment.isHeadless());

		CustomPanoramas.ensureDirectory();
		PanoramaEngine.LOGGER.info("Custom panoramas are read from {}", CustomPanoramas.directory());
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> PanoramaManager.applyOnStartup(client.getTextureManager()));
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> PanoramaManager.releaseAll());
		PanoramaScreenshot.initialize();
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			PanoramaManager.tickVideo();
			PanoramaScreenshot.onClientTick();
			PanoramaRotator.tick(client);
		});
		ScreenEvents.BEFORE_INIT.register(PanoramaMouseControl::onScreenInit);
	}
}
