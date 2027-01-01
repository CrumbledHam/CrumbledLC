import java.util.HashMap;
import java.util.Map;

public class CrumbledLCListener extends PluginListener {
	
	private final Map<String, PendingAction > pendingactions = new HashMap<String, PendingAction>();
	
	LockedChestManager manager;
	
	public CrumbledLCListener(LockedChestManager manager) {
		this.manager = manager;
		
		
		
	}
	
	@Override
	public void onLogin(Player player) {
		
		String name = player.getName();
		manager.addPlayer(name);
	}
	
	@Override
	public void onDisconnect(Player player) {
		pendingactions.remove(player.getName());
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
		PendingAction action = pendingactions.remove(player.getName());
		
		if(action != null) {
			if(blockClicked.getType() == 54) {
				switch(action.type) {
				case Lock:
					handleLock(player, blockClicked);
					break;
					
				case Unlock:
					handleUnlock(player, blockClicked);
					break;

				case Add:
					handleAddPlayer(player, blockClicked, action.argument);
					break;
					
				case Remove:
					handleRemovePlayer(player, blockClicked, action.argument);
					break;
					
				case Info:
					handleInfo(player, blockClicked);
					break;
		
				}
				
			}else {
				switch(action.type) {
				case Lock:
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can only lock chests!");
					break;
					
				case Unlock:
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can only unlock chests!");
					break;

				case Add:
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can only add allowed players to chests!");
					break;
					
				case Remove:
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can only remove allowed players from chests!");
					break;
					
				case Info:
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Can only get info from chests!!");
					break;
		
				}
	
			}
		}else {
			if(blockClicked.getType() == 54) {
				handleOpen(player, blockClicked);
			}
		}
		
	}
	@Override
	public boolean onBlockPlace(Player player, Block blockPlaced, Block blockClicked, Item inhand) {

		if(blockPlaced.getType() == 54) {
			Block adjacent = manager.getAdjacentChest(blockPlaced);
			
			//There is a double chest!
			if(adjacent != null) {
				LockData adjdata = manager.getLockedChest(adjacent.getWorld().getType().getId(),adjacent.getX(), adjacent.getY(), adjacent.getZ());
				
				//Oh no it has a lock
				if(adjdata != null) {
					
					//Player is the owner
					if(adjdata.owner.equalsIgnoreCase(player.getName())) {
						
						//Merge with other chests lock
						manager.copyLockedChest(adjacent.getWorld().getType().getId(),adjacent.getX(), adjacent.getY(), adjacent.getZ(), blockPlaced.getX(), blockPlaced.getY(), blockPlaced.getZ());
						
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
					LockData data = manager.getLockedChest(block.getWorld().getType().getId(), block.getX(), block.getY(), block.getZ());
					
					//If it has a lock
					if(data != null) {
						
						//If its the owner
						if(player.getName().equalsIgnoreCase(data.owner)) {
							manager.removeLockedChest(block.getWorld().getType().getId(), block.getX(), block.getY(), block.getZ());
							player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Lock destroyed");
						}else {
							//Prevent destroy
							return true;
						}
					}
				}
		return false;
		
	}
	@Override
	public boolean onOpenInventory(Player player, Inventory inventory) {
		if (inventory instanceof Chest) {
			Chest chest = (Chest) inventory;
			LockData data = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
			if (data != null) {
				if (data.allowed(player.getName())) {
					return false;
				} else {
					return true;
				}
			}
		} else if (inventory instanceof DoubleChest) {
			DoubleChest doubleChest = (DoubleChest) inventory;
			LockData data = manager.getLockedChest(doubleChest.getWorld().getType().getId() ,doubleChest.getX(), doubleChest.getY(), doubleChest.getZ());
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
	
	
	private void handleOpen(Player player, Block chest) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		
		if(chestData != null) {
			if(!chestData.allowed(player.getName())){
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Chest is locked!");
			}
		}
	}
	
	private void handleLock(Player player, Block chest) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		
		if(chestData != null) {
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Chest is already locked!");
			
		}else {
			
			manager.addLockedChest(player.getName(), chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
			
			Block adjacentChest = manager.getAdjacentChest(chest);
			
			
			if(adjacentChest != null) {
				manager.addLockedChest(player.getName(), adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ());
			}
			
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Chest locked!");
		}
		
	}
	
	private void handleUnlock(Player player, Block chest) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		
		if(chestData != null) {
			if(chestData.owner.equalsIgnoreCase(player.getName())) {
				manager.removeLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
				
				Block adjacentChest = manager.getAdjacentChest(chest);
				
				if(adjacentChest != null) {
					manager.removeLockedChest(adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ());
				}
				
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Chest unlocked!");
			}else {
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can not unlock this chest!");
			}
		}else {
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
		}
		
	}
	
	private void handleAddPlayer(Player player, Block chest, String addedPlayer) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		if(chestData != null) {
			if(chestData.owner.equalsIgnoreCase(player.getName())) {
				if(chestData.allowed(addedPlayer.toLowerCase())) {
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Player is already added!");
					return;
				}
				
				manager.addAllowedPlayer(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ(), addedPlayer.toLowerCase());
				
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Player added!");
				
				Block adjacentChest = manager.getAdjacentChest(chest);
				
				if(adjacentChest != null) {
					LockData adjacentLock = manager.getLockedChest(adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ());
					if(adjacentLock != null) {
						manager.addAllowedPlayer(adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ(), addedPlayer.toLowerCase());
					}
					
				}
				
			}else {
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can't add players!");
			}
			
		}else {
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
		}
		
	}
	
	private void handleRemovePlayer(Player player, Block chest, String removedPlayer) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		if(chestData != null) {
			if(chestData.owner.equalsIgnoreCase(player.getName())) {
				if(!chestData.allowed(removedPlayer.toLowerCase())) {
					player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "Player is already removed!");
					return;
				}
				manager.removeAllowedPlayer(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ(), removedPlayer.toLowerCase());
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.LightPurple + "Player removed!");
				
				Block adjacentChest = manager.getAdjacentChest(chest);
				if(adjacentChest != null) {
					LockData adjacentLock = manager.getLockedChest(adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ());
					if(adjacentLock != null) {
						manager.removeAllowedPlayer(adjacentChest.getWorld().getType().getId(),adjacentChest.getX(), adjacentChest.getY(), adjacentChest.getZ(), removedPlayer.toLowerCase());
					}
				}
			}else {
				player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "You can't remove players!");
			}
		}else {
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
		}
	}
	
	private void handleInfo(Player player, Block chest) {
		LockData chestData = manager.getLockedChest(chest.getWorld().getType().getId(),chest.getX(), chest.getY(), chest.getZ());
		if(chestData != null) {
			player.sendMessage(Colors.LightBlue + "Owner: " + Colors.White + chestData.owner);
			if(chestData.allowedlist.isEmpty()) {
				player.sendMessage(Colors.Yellow + "Allowed: None");
				return;
			}else {
				 StringBuilder list = new StringBuilder();
                 for (int i = 0; i < chestData.allowedlist.size(); i++) {
                     if (i > 0) list.append(", ");
                     list.append(chestData.allowedlist.get(i));
                 }
                 player.sendMessage(Colors.Yellow + "Allowed: " + Colors.White + list.toString());
				
			}
		}else {
			player.sendMessage(Colors.Green + "[Chest Lock] " + Colors.Red + "This chest does not have a lock!");
		}
		
	}
	
	public void disable() {
		pendingactions.clear();
	}
	
	

}
