import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;



public class CrumbledLC extends Plugin {
	

	private final Logger log = Logger.getLogger("Minecraft");
	
	private String author = "CrumbledHam";
	private String plugin = "CrumbledLC";
	private String version = "v0.1";
	
	private final ExecutorService async = Executors.newSingleThreadExecutor();
	
	private final Map<String, LockData > LockedChests = new ConcurrentHashMap<String, LockData>();
	private final Map<String, PendingAction > pendingactions = new HashMap<String, PendingAction>();
	
	private String URL = null;
	private String USER = null;
	private String PASSWORD = null;

	@Override
	public void disable() {
		// TODO Auto-generated method stub
		
		async.shutdown();
        try {
            if (!async.awaitTermination(5, TimeUnit.SECONDS)) {
            	async.shutdownNow();
            }
        } catch (InterruptedException e) {
        	async.shutdownNow();
        }
        
        LockedChests.clear();
        pendingactions.clear();
		
		log.info(plugin + " " + version + " by " + author + " has been disabled!");
		
	}

	@Override
	public void enable() {
		// TODO Auto-generated method stub
		
		log.info(plugin + " " + version + " by " + author + " has been enabled!");
		
	}
	
	@Override
	public void initialize() {
		
		PropertiesFile sqlproperty = new PropertiesFile("CrumbledLC.properties");
		
		URL = sqlproperty.getString("URL","");
		USER = sqlproperty.getString("USER","");
		PASSWORD = sqlproperty.getString("PASSWORD","");
		
		if(URL == null || USER == null || PASSWORD == null) {
			log.info("SQL credentials has not been added!");
			etc.getLoader().disablePlugin("CrumbledLC");
			return;
		}
		
		try {
			Class.forName("org.mariadb.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			e.printStackTrace();
		}
		
		createTables();
		loadAllChests();
		
		PluginListener listener = new CrumbledLCListener();
		etc.getLoader().addListener(PluginLoader.Hook.COMMAND, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_PLACE, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_BROKEN, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.OPEN_INVENTORY, listener, this, PluginListener.Priority.MEDIUM);
//		etc.getLoader().addListener(PluginLoader.Hook.COMPLEX_BLOCK_CHANGE, listener, this, PluginListener.Priority.MEDIUM);
//		etc.getLoader().addListener(PluginLoader.Hook.COMPLEX_BLOCK_SEND, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.BLOCK_RIGHTCLICKED, listener, this, PluginListener.Priority.MEDIUM);
		etc.getLoader().addListener(PluginLoader.Hook.LOGIN, listener, this, PluginListener.Priority.MEDIUM);
	}
	
	public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
	
	public void runAsync(Runnable task) {
		async.submit(task);
	}
	
private void createTables() {
		
		String userTable = "CREATE TABLE IF NOT EXISTS users("
				+ "id INT AUTO_INCREMENT PRIMARY KEY, "
				+ "player VARCHAR(16) NOT NULL UNIQUE);";
		
		String chestsTable = "CREATE TABLE IF NOT EXISTS chests ("
		        + "id INT AUTO_INCREMENT PRIMARY KEY, "
		        + "owner_id INT NOT NULL, "
		        + "world INT NOT NULL, "
		        + "x INT NOT NULL, "
		        + "y INT NOT NULL, "
		        + "z INT NOT NULL, "
		        + "UNIQUE KEY unique_location (world, x, y, z), "
		        + "FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE CASCADE"
		        + ");";
		
		String allowedTable = "CREATE TABLE IF NOT EXISTS allowedPlayers ("
		        + "chest_id INT NOT NULL, "
		        + "user_id INT NOT NULL, "
		        + "PRIMARY KEY (chest_id, user_id), "
		        + "FOREIGN KEY (chest_id) REFERENCES chests(id) ON DELETE CASCADE, "
		        + "FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE"
		        + ");";
		
		try(Connection conn = getConnection();
				Statement majig = conn.createStatement()){
			majig.executeUpdate(userTable);
			majig.executeUpdate(chestsTable);
			majig.executeUpdate(allowedTable);
			
		}catch(SQLException e) {
			e.printStackTrace();
		}
	}
	
	private String makeKey(int x, int y, int z) {
        return x + "," + y + "," + z;
    }
	
	private void loadAllChests() {
		LockedChests.clear();
		
		String sql = "SELECT chest.x, chest.y, chest.z, owner_user.player AS owner, allowed_user.player AS allowed_player "
		        + "FROM chests chest "
		        + "JOIN users owner_user ON chest.owner_id = owner_user.id "
		        + "LEFT JOIN allowedPlayers allowed ON chest.id = allowed.chest_id "
		        + "LEFT JOIN users allowed_user ON allowed.user_id = allowed_user.id";
		
		try(Connection conn = getConnection();
				PreparedStatement majig = conn.prepareStatement(sql);
				ResultSet rs = majig.executeQuery()){
			while(rs.next()) {
				int x = rs.getInt("x");
				int y = rs.getInt("y");
				int z = rs.getInt("z");
				
				LockData data = LockedChests.get(makeKey(x,y,z));
				if(data == null) {
					String owner = rs.getString("owner");
					data = new LockData(owner);
					LockedChests.put(makeKey(x,y,z), data);
				}
				
				String allowedPlayer = rs.getString("allowed_player");
				if(allowedPlayer != null) {
					data.allowedlist.add(allowedPlayer.toLowerCase());
				}
			}
					
		}catch(SQLException e) {
			e.printStackTrace();
		}
	}
	
	private LockData getLockedChest(int x, int y, int z) {
		return LockedChests.get(makeKey(x,y,z));

	}
	
	private void addLockedChest(String owner, int x, int y, int z) {
		
		LockedChests.put(makeKey(x,y,z), new LockData(owner));
		
		runAsync(()->{
			String sql = "REPLACE INTO chests (owner_id, world, x, y, z) "
			        + "SELECT id, ?, ?, ?, ? FROM users WHERE player = ?";

			
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setInt(1, 0);        
				majig.setInt(2, x);        
				majig.setInt(3, y);        
				majig.setInt(4, z);        
				majig.setString(5, owner);

				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	}
	
	private void removeLockedChest(int x, int y, int z) {
		
		LockedChests.remove(makeKey(x,y,z));
		
		runAsync(()->{
			String sql = "DELETE FROM chests WHERE x = ? AND y = ? AND z = ?";
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setInt(1, x);
				majig.setInt(2, y);
				majig.setInt(3, z);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	}
	
	private void addAllowedPlayer(int x, int y, int z, String player) {
		
		LockedChests.get(makeKey(x,y,z)).allowedlist.add(player.toLowerCase());
		
		runAsync(()->{
			String sql = "INSERT IGNORE INTO allowedPlayers (chest_id, user_id) "
			        + "SELECT c.id, u.id "
			        + "FROM chests c "
			        + "JOIN users u ON u.player = ? "
			        + "WHERE c.x = ? AND c.y = ? AND c.z = ?";
			
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setString(1, player);
				majig.setInt(2, x);
				majig.setInt(3, y);
				majig.setInt(4, z);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	}
	
	private void removeAllowedPlayer(int x, int y, int z, String player) {
		LockedChests.get(makeKey(x,y,z)).allowedlist.remove(player.toLowerCase());
		
		runAsync(()->{
			String sql = "DELETE allow FROM allowedPlayers allow "
			        + "INNER JOIN chests chest ON allow.chest_id = chest.id "
			        + "INNER JOIN users u ON allow.user_id = u.id "
			        + "WHERE u.player = ? AND chest.x = ? AND chest.y = ? AND chest.z = ?";
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setString(1, player);
				majig.setInt(2, x);
				majig.setInt(3, y);
				majig.setInt(4, z);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
		
	}
	
	private void copyLockedChest(int sourcex, int sourcey, int sourcez, int targetx, int targety, int targetz) {
		
		LockData data = LockedChests.get(makeKey(sourcex, sourcey, sourcez));
		
		if(data == null) {
			return;
		}
		
		LockedChests.put(makeKey(targetx, targety, targetz), new LockData(data));
		
		runAsync(()->{
			String copyChestSQL = "INSERT INTO chests (owner_id, world, x, y, z) "
			        + "SELECT owner_id, 0, ?, ?, ? "
			        + "FROM chests WHERE x = ? AND y = ? AND z = ?";


			String copyPlayersSQL = "INSERT INTO allowedPlayers (chest_id, user_id) "
			        + "SELECT ?, allowed.user_id "
			        + "FROM allowedPlayers allowed "
			        + "INNER JOIN chests chest ON allowed.chest_id = chest.id "
			        + "WHERE chest.x = ? AND chest.y = ? AND chest.z = ?";

		    try (Connection conn = getConnection()) {
		        conn.setAutoCommit(false);

		        try {
		            int newChestID = -1;

		            try (PreparedStatement chestmajig = conn.prepareStatement(copyChestSQL, Statement.RETURN_GENERATED_KEYS)) {
		                chestmajig.setInt(1, targetx);
		                chestmajig.setInt(2, targety);
		                chestmajig.setInt(3, targetz);
		                chestmajig.setInt(4, sourcex);
		                chestmajig.setInt(5, sourcey);
		                chestmajig.setInt(6, sourcez);

		                int affectedRows = chestmajig.executeUpdate();
		                if (affectedRows == 0) {
		                    conn.rollback();
		                    return;
		                }

		                try (ResultSet generatedKeys = chestmajig.getGeneratedKeys()) {
		                    if (generatedKeys.next()) {
		                        newChestID = generatedKeys.getInt(1);
		                    } else {
		                        conn.rollback();
		                        return;
		                    }
		                }
		            }

		            try (PreparedStatement allowedmajig = conn.prepareStatement(copyPlayersSQL)) {
		                allowedmajig.setInt(1, newChestID);
		                allowedmajig.setInt(2, sourcex);
		                allowedmajig.setInt(3, sourcey);
		                allowedmajig.setInt(4, sourcez);
		                allowedmajig.executeUpdate();
		            }

		            conn.commit();

		        } catch (SQLException e) {
		            conn.rollback();
		            e.printStackTrace();
		        }

		    } catch (SQLException e) {
		        e.printStackTrace();
		    }
		});
	    
	}
	
	private Block getAdjacentChest(Block block) {
		
		if(block == null) {
			return null;
		}
		
		int x = block.getX();
		int y = block.getY();
		int z = block.getZ();
		
		Block north = etc.getServer().getBlockAt(x+1, y, z);
		if(north != null && north.getType() == 54) {
			return north;
		}
		
		Block south = etc.getServer().getBlockAt(x-1, y, z);
		if(south != null && south.getType() == 54) {
			return south;
		}
		
		Block east = etc.getServer().getBlockAt(x, y, z+1);
		if(east != null && east.getType() == 54) {
			return east;
		}
		
		Block west = etc.getServer().getBlockAt(x, y, z-1);
		if(west != null && west.getType() == 54) {
			return west;
		}
		
		return null;
	}
	
	private boolean isChestValid(Block block) {
		if(block == null) {
			return false;
		}
		
		int x = block.getX();
		int y = block.getY();
		int z = block.getZ();
		
		boolean n = false;
		boolean s = false;
		boolean e = false;
		boolean w = false;
		
		Block north = etc.getServer().getBlockAt(x+1, y, z);
		if(north != null && north.getType() == 54) {
			n = true;
			Block northnorth = etc.getServer().getBlockAt(x+2, y, z);
			if(northnorth != null && northnorth.getType() == 54) {
				return false;
			}
		}
		
		Block south = etc.getServer().getBlockAt(x-1, y, z);
		if(south != null && south.getType() == 54) {
			if(n) {
				return false;
			}
			s = true;
			Block southsouth = etc.getServer().getBlockAt(x-2, y, z);
			if(southsouth != null && southsouth.getType() == 54) {
				return false;
			}
		}
		
		Block east = etc.getServer().getBlockAt(x, y, z+1);
		if(east != null && east.getType() == 54) {
			if(n || s) {
				return false;
			}
			e = true;
			Block easteast = etc.getServer().getBlockAt(x, y, z+2);
			if(easteast != null && easteast.getType() == 54) {
				return false;
			}
		}
		
		Block west = etc.getServer().getBlockAt(x, y, z-1);
		if(west != null && west.getType() == 54) {
			if(e || n || s) {
				return false;
			}
			
			w = true;
			
			Block westwest = etc.getServer().getBlockAt(x, y, z-2);
			if(westwest != null && westwest.getType() == 54) {
				return false;
			}
		}
		
		if(n || e) {
			Block northeast = etc.getServer().getBlockAt(x+1, y, z+1);
			if(northeast != null && northeast.getType() == 54) {
				return false;
			}
		}
		
		if(s || e) {
			Block southeast = etc.getServer().getBlockAt(x-1, y, z+1);
			if(southeast != null && southeast.getType() == 54) {
				return false;
			}
		}
		
		if(n || w) {
			Block northwest = etc.getServer().getBlockAt(x+1, y, z-1);
			if(northwest != null && northwest.getType() == 54) {
				return false;
			}
		}
		
		if(s || w) {
			Block southwest = etc.getServer().getBlockAt(x-1, y, z-1);
			if(southwest != null && southwest.getType() == 54) {
				return false;
			}
		}
		return true;
	}
	
	private void addPlayer(String name) {
    	runAsync(()->{
    		String sql = "INSERT IGNORE INTO users (player) VALUES (?);";
        	try(Connection conn = getConnection();
    				PreparedStatement majig = conn.prepareStatement(sql)){
    			majig.setString(1, name);
    			
    			majig.executeUpdate();
    			
    		}catch(SQLException e) {
    			e.printStackTrace();
    		}
    	});
    }
	
	
	
	public class CrumbledLCListener extends PluginListener{
		
		@Override
		public void onLogin(Player player) {
			
			String name = player.getName();
			addPlayer(name);
		}
		
		
		@Override
		public boolean onCommand(Player player, String[] split) {
			if(split[0].equalsIgnoreCase("/lock") && player.canUseCommand("/lock")) {
				if(split.length == 1) {
					pendingactions.put(player.getName(), new PendingAction(PendingAction.Type.Lock, null));
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Right click a chest to lock it!");
					return true;
					
				}else if(split.length == 3) {
					if(split[1].equalsIgnoreCase("add")){
						Player addedPlayer = etc.getServer().getPlayer(split[2]);
						if(addedPlayer != null) {
							pendingactions.put(player.getName(), new PendingAction(PendingAction.Type.Add, addedPlayer.getName()));
							player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Right click a chest to add a player!");
							return true;
						}else {
							player.sendMessage(Colors.Red + "Invalid player");
							return true;
						}
						
					}else if(split[1].equalsIgnoreCase("remove")) {
						
						pendingactions.put(player.getName(), new PendingAction(PendingAction.Type.Remove, split[2]));
						player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Right click a chest to remove a player!");
						return true;
		
					}else {
						player.sendMessage(Colors.Red + "/lock {add/remove} {player}");
						return true;
					}
				}else if(split.length == 2) {
					if(split[1].equalsIgnoreCase("info")) {
						pendingactions.put(player.getName(), new PendingAction(PendingAction.Type.Info, null));
						player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Right click a chest to get the info!");
						return true;
					}
					player.sendMessage(Colors.Red + "/lock {add/remove} {player}");
					return true;
				}
				
				
			}else if(split[0].equalsIgnoreCase("/unlock") && player.canUseCommand("/unlock")) {
				pendingactions.put(player.getName(), new PendingAction(PendingAction.Type.Unlock, null));
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Right click a chest to unlock it !");
				return true;
				
			}
			
			return false;
		}
		
		@Override
		public void onBlockRightClicked(Player player, Block blockClicked, Item inhand) {
			//If the block is clicked
					if(blockClicked != null) {
						
						//Chest
						if(blockClicked.getType() == 54) {
							
							PendingAction action = pendingactions.remove(player.getName());
							LockData data = getLockedChest(blockClicked.getX(), blockClicked.getY(), blockClicked.getZ());
							Block adjacent = getAdjacentChest(blockClicked);
							LockData adjdata = null;
							
							if(adjacent != null) {
								adjdata = getLockedChest(adjacent.getX(), adjacent.getY(), adjacent.getZ());
							}
							
							//If the player has an action
							if(action != null) {
								
								//Player has performed lock action
								if(action.type == PendingAction.Type.Lock) {
									
									
									//Check if it already has a lock
									if(data != null) {
										//Cant lock this chest!
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Chest is already locked!");
										return;
										
									}else {
										
										//This chest is a double chest!
										if(adjacent != null) {
											if(!isChestValid(adjacent)){
												player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Adjacent chest was illegal!");
												
											}else {
												//Create 2nd chest lock
												addLockedChest(player.getName(), adjacent.getX(), adjacent.getY(), adjacent.getZ());
											}
											
										}
										
										//Chest is not locked
										
										//Create the lock
										
										addLockedChest(player.getName(), blockClicked.getX(), blockClicked.getY(), blockClicked.getZ());
										
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Chest locked!");
										
										return;
										
									}

									//Player has performed unlock action
								}else if(action.type == PendingAction.Type.Unlock) {
									
									//If the chest has a lock
									if(data != null) {
										
										//If the player is the owner of the lock
										if(data.owner.equalsIgnoreCase(player.getName())) {
											
											
											//Delete double chest
											if(adjacent != null) {
												removeLockedChest(adjacent.getX(), adjacent.getY(), adjacent.getZ());
											}
											
											removeLockedChest(blockClicked.getX(), blockClicked.getY(), blockClicked.getZ());
											
							
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Chest unlocked!");
											
											return;
										}else {
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can not unlock this chest!");
											
											return;
										}
										//If it does not have a lock
									}else {
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
										
										return;
									}
								
								}else if(action.type == PendingAction.Type.Add) {

									
									if(data != null) {
										if(data.owner.equalsIgnoreCase(player.getName())) {
											if(data.allowed(action.argument.toLowerCase())) {
												player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Player is already added!");
												return;
											}
											addAllowedPlayer(blockClicked.getX(), blockClicked.getY(), blockClicked.getZ(), action.argument.toLowerCase());
											
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Player added!");
											
											if(adjacent != null) {
												if(adjdata != null) {
													addAllowedPlayer(adjacent.getX(), adjacent.getY(), adjacent.getZ(), action.argument.toLowerCase());
												}
												
											}
											
											
											return;
										}else {
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can't add players!");
											return;
										}
										
									}else {
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
										return;
									}
								}else if(action.type == PendingAction.Type.Remove) {
									
									if(data != null) {
										if(data.owner.equalsIgnoreCase(player.getName())) {
											if(!data.allowed(action.argument.toLowerCase())) {
												player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Player is already removed!");
												return;
											}
											removeAllowedPlayer(blockClicked.getX(), blockClicked.getY(), blockClicked.getZ(), action.argument.toLowerCase());
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Player removed!");
											
											if(adjacent != null) {
												if(adjdata != null) {
													removeAllowedPlayer(adjacent.getX(), adjacent.getY(), adjacent.getZ(), action.argument.toLowerCase());
												}
											}
											return;
										}else {
											player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can't remove players!");
											return;
										}
									}else {
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
										return;
									}
								}else if(action.type == PendingAction.Type.Info) {
									if(data != null) {
										player.sendMessage(Colors.LightBlue + "Owner: " + Colors.White + data.owner);
										if(data.allowedlist.isEmpty()) {
											player.sendMessage(Colors.Yellow + "Allowed: None");
											return;
										}else {
											 StringBuilder list = new StringBuilder();
							                 for (int i = 0; i < data.allowedlist.size(); i++) {
							                     if (i > 0) list.append(", ");
							                     list.append(data.allowedlist.get(i));
							                 }
							                 player.sendMessage(Colors.Yellow + "Allowed: " + Colors.White + list.toString());
							                 return;
											
										}
									}else {
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
										return;
									}
									
								}
								
							}else {
								if(data != null) {
									if(!data.allowed(player.getName())) {
										player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest is locked!");
										return;
									}
								}
							}
						}
						
					}
		}
		@Override
		public boolean onBlockPlace(Player player, Block blockPlaced, Block blockClicked, Item inhand) {

			if(blockPlaced.getType() == 54) {
				if(!isChestValid(blockPlaced)) {
					return true;
				}
				Block adjacent = getAdjacentChest(blockPlaced);
				
				//There is a double chest!
				if(adjacent != null) {
					LockData adjdata = getLockedChest(adjacent.getX(), adjacent.getY(), adjacent.getZ());
					
					//Oh no it has a lock
					if(adjdata != null) {
						
						//Player is the owner
						if(adjdata.owner.equalsIgnoreCase(player.getName())) {
							
							//Merge with other chests lock
							copyLockedChest(adjacent.getX(), adjacent.getY(), adjacent.getZ(), blockPlaced.getX(), blockPlaced.getY(), blockPlaced.getZ());
							
							player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Locks merged!");
							
							return false;
							
							//Not the owner
						}else {
							player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can not place chest there!");
							return true;
						}
					}
				}
			}
			return false;
		}
		
		@Override
		public boolean onBlockBreak(Player player, Block block) {
			//If its a chest
					if(block.getType() == 54) {
						LockData data = getLockedChest(block.getX(), block.getY(), block.getZ());
						
						//If it has a lock
						if(data != null) {
							
							//If its the owner
							if(player.getName().equalsIgnoreCase(data.owner)) {
								removeLockedChest(block.getX(), block.getY(), block.getZ());
								player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Lock destroyed");
							}else {
								//Prevent destroy
								return true;
							}
						}
					}
			return false;
			
		}
//		@Override
//		public boolean onComplexBlockChange(Player player, ComplexBlock block) {
//			
//			if(!(block instanceof Chest)) {
//				return false;
//			}
//
//			LockData data = getLockedChest(block.getX(), block.getY(), block.getZ());
//			
//			if(data != null) {
//				if(data.allowed(player.getName())) {
//					return false;
//				}else {
//					return true;
//				}
//			}
//			
//			return false;
//		}
//		
//		@Override
//		public boolean onSendComplexBlock(Player player, ComplexBlock block) {
//			
//			if(!(block instanceof Chest)) {
//				return false;
//			}
//			
//			LockData data = getLockedChest(block.getX(), block.getY(), block.getZ());
//			
//			if(data != null) {
//				if(data.allowed(player.getName())) {
//					return false;
//				}else {
//					return true;
//				}
//			}
//			
//			return false;
//		}
		
		@Override
		public boolean onOpenInventory(Player player, Inventory inventory) {
			if (inventory instanceof Chest) {
				Chest chest = (Chest) inventory;
				LockData data = getLockedChest(chest.getX(), chest.getY(), chest.getZ());
				if (data != null) {
					if (data.allowed(player.getName())) {
						return false;
					} else {
						return true;
					}
				}
			} else if (inventory instanceof DoubleChest) {
				DoubleChest doubleChest = (DoubleChest) inventory;
				LockData data = getLockedChest(doubleChest.getX(), doubleChest.getY(), doubleChest.getZ());
				if (data != null) {
					if (data.allowed(player.getName())) {
						return false;
					} else {
						return true;
					}
				}
			}
			return false;
		}
	}
}
	

class LockData{
	String owner;
	
		List<String> allowedlist = new ArrayList<String>();
	
	public LockData(String owner) {
		
		this.owner=owner;
	}
	
	boolean allowed(String name) {
		if(name.equalsIgnoreCase(owner)) {
			return true;
		}
		
		return allowedlist.contains(name.toLowerCase());
	}
	
	public LockData(LockData other) {
        this.owner = other.owner;
        this.allowedlist = new ArrayList<String>(other.allowedlist);
    }
}

class PendingAction{
	enum Type {Lock,Unlock,Info,Add,Remove}
	Type type;
	String argument;
	
	public PendingAction(Type type, String argument) {
		this.type=type;
		
		if(argument != null) {
			this.argument = argument;
		}
	}
	
}
