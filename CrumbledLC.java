import java.util.logging.Logger;

public class CrumbledLC extends Plugin {
	
	private final Logger log = Logger.getLogger("Minecraft");
	
	private String author = "CrumbledHam";
	private String plugin = "CrumbledLC";
	private String version = "v0.2";
	
	private LockedChestManager manager = new LockedChestManager(log);
	private CrumbledLCListener listener = new CrumbledLCListener(manager);

	@Override
	public void disable() {
		// TODO Auto-generated method stub
		
		log.info(plugin + " " + version + " by " + author + " has been disabled!");
		manager.disable();
		listener.disable();
		
	}

	@Override
	public void enable() {
		// TODO Auto-generated method stub
		log.info(plugin + " " + version + " by " + author + " has been enabled!");
		
	}
	
	@Override
	public void initialize() {
		
		etc.getLoader().addListener(PluginLoader.Hook.COMMAND, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_PLACE, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_BROKEN, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.COMPLEX_BLOCK_CHANGE, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.COMPLEX_BLOCK_SEND, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_RIGHTCLICKED, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.LOGIN, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.DISCONNECT, listener, this, PluginListener.Priority.MEDIUM);
		
	}

}
