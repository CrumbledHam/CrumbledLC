import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

public class LockedChestManager {
	
	private final Map<String, LockData > LockedChests = new ConcurrentHashMap<String, LockData>();
	
	private Logger log;
	private final ExecutorService async = Executors.newSingleThreadExecutor();
	
	private String URL;
	private String USER;
	private String PASSWORD;
	
	public LockedChestManager(Logger log) {
		this.log = log;
		
		getCredentials();
		createTables();
		loadAllChests();
		
	}
	
	public void disable() {
		async.shutdown();
        try {
            if (!async.awaitTermination(5, TimeUnit.SECONDS)) {
            	async.shutdownNow();
            }
        } catch (InterruptedException e) {
        	async.shutdownNow();
        }
        
        LockedChests.clear();
	}
	
	private void getCredentials() {
		PropertiesFile sqlproperty = new PropertiesFile("CrumbledLC.properties");
		
		URL = sqlproperty.getString("URL","");
		USER = sqlproperty.getString("USER","");
		PASSWORD = sqlproperty.getString("PASSWORD","");
		
		if(URL.isEmpty() || USER.isEmpty() || PASSWORD.isEmpty()) {
			
			log.severe("SQL credentials has not been added!");
		}
		
		try {
			Class.forName("org.mariadb.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			e.printStackTrace();
		}
	}
	
	private Connection getConnection() throws SQLException {
        return DriverManager.getConnection(URL, USER, PASSWORD);
    }
	
	private void runAsync(Runnable task) {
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
	
	private String makeKey(int world, int x, int y, int z) {
        return world + ":" + x + "," + y + "," + z;
    }
	
	public void loadAllChests() {
		LockedChests.clear();
		
		String sql = "SELECT chest.world, chest.x, chest.y, chest.z, owner_user.player AS owner, allowed_user.player AS allowed_player "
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
				int world = rs.getInt("world");
				
				LockData data = LockedChests.get(makeKey(world,x,y,z));
				if(data == null) {
					String owner = rs.getString("owner");
					data = new LockData(owner);
					LockedChests.put(makeKey(world,x,y,z), data);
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
	
	public LockData getLockedChest(int world, int x, int y, int z) {
		return LockedChests.get(makeKey(world,x,y,z));

	}
	public void addLockedChest(String owner, int world, int x, int y, int z) {
		
		LockedChests.put(makeKey(world, x,y,z), new LockData(owner));
		
		runAsync(()->{
			String sql = "REPLACE INTO chests (owner_id, world, x, y, z) "
			        + "SELECT id, ?, ?, ?, ? FROM users WHERE player = ?";

			
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setInt(1, world);        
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
	
	public void removeLockedChest(int world, int x, int y, int z) {
		
		LockedChests.remove(makeKey(world, x,y,z));
		
		runAsync(()->{
			String sql = "DELETE FROM chests WHERE x = ? AND y = ? AND z = ? AND world = ?";
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setInt(1, x);
				majig.setInt(2, y);
				majig.setInt(3, z);
				majig.setInt(4, world);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	}
	
	
	public void addAllowedPlayer(int world, int x, int y, int z, String player) {
		
		LockedChests.get(makeKey(world,x,y,z)).allowedlist.add(player.toLowerCase());
		
		runAsync(()->{
			String sql = "INSERT IGNORE INTO allowedPlayers (chest_id, user_id) "
			        + "SELECT c.id, u.id "
			        + "FROM chests c "
			        + "JOIN users u ON u.player = ? "
			        + "WHERE c.x = ? AND c.y = ? AND c.z = ? AND c.world = ?";
			
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setString(1, player);
				majig.setInt(2, x);
				majig.setInt(3, y);
				majig.setInt(4, z);
				majig.setInt(5, world);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	}
	
	public void removeAllowedPlayer(int world, int x, int y, int z, String player) {
		LockedChests.get(makeKey(world,x,y,z)).allowedlist.remove(player.toLowerCase());
		
		runAsync(()->{
			String sql = "DELETE allow FROM allowedPlayers allow "
			        + "INNER JOIN chests chest ON allow.chest_id = chest.id "
			        + "INNER JOIN users u ON allow.user_id = u.id "
			        + "WHERE u.player = ? AND chest.x = ? AND chest.y = ? AND chest.z = ? AND chest.world = ?";
			try(Connection conn = getConnection();
					PreparedStatement majig = conn.prepareStatement(sql)){
				majig.setString(1, player);
				majig.setInt(2, x);
				majig.setInt(3, y);
				majig.setInt(4, z);
				majig.setInt(5, world);
				
				majig.executeUpdate();
				
			}catch(SQLException e) {
				e.printStackTrace();
			}
		});
	
	}
	
	public void copyLockedChest(int world, int sourcex, int sourcey, int sourcez, int targetx, int targety, int targetz) {
		
		LockData data = LockedChests.get(makeKey(world, sourcex, sourcey, sourcez));
		
		if(data == null) {
			return;
		}
		
		LockedChests.put(makeKey(world, targetx, targety, targetz), new LockData(data));
		
		runAsync(()->{
			String copyChestSQL = "INSERT INTO chests (owner_id, world, x, y, z) "
			        + "SELECT owner_id, ?, ?, ?, ? "
			        + "FROM chests WHERE x = ? AND y = ? AND z = ? AND world = ?";


			String copyPlayersSQL = "INSERT INTO allowedPlayers (chest_id, user_id) "
			        + "SELECT ?, allowed.user_id "
			        + "FROM allowedPlayers allowed "
			        + "INNER JOIN chests chest ON allowed.chest_id = chest.id "
			        + "WHERE chest.x = ? AND chest.y = ? AND chest.z = ? AND chest.world = ?";

		    try (Connection conn = getConnection()) {
		        conn.setAutoCommit(false);

		        try {
		            int newChestID = -1;

		            try (PreparedStatement chestmajig = conn.prepareStatement(copyChestSQL, Statement.RETURN_GENERATED_KEYS)) {
		            	chestmajig.setInt(1, world);
		                chestmajig.setInt(2, targetx);
		                chestmajig.setInt(3, targety);
		                chestmajig.setInt(4, targetz);
		                chestmajig.setInt(5, sourcex);
		                chestmajig.setInt(6, sourcey);
		                chestmajig.setInt(7, sourcez);
		                chestmajig.setInt(8, world);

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
		                allowedmajig.setInt(5, world);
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
	
	public Block getAdjacentChest(Block block) {
		
		if(block == null) {
			return null;
		}
		
		World world = block.getWorld();
		
		int x = block.getX();
		int y = block.getY();
		int z = block.getZ();
		
		Block north = world.getBlockAt(x+1, y, z);
		if(north != null && north.getType() == 54) {
			return north;
		}
		
		Block south = world.getBlockAt(x-1, y, z);
		if(south != null && south.getType() == 54) {
			return south;
		}
		
		Block east = world.getBlockAt(x, y, z+1);
		if(east != null && east.getType() == 54) {
			return east;
		}
		
		Block west = world.getBlockAt(x, y, z-1);
		if(west != null && west.getType() == 54) {
			return west;
		}
		
		return null;
	}
	
	public boolean isChestValid(Block block) {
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
	
	public void updateChest(int x, int y, int z) {
		ComplexBlock chest = etc.getServer().getComplexBlock(x, y, z);
		if(chest != null) {
			chest.update();
		}
	}
	
	public void addPlayer(String name) {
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
}
