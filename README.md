# CrumbledLC

This version is for a1.2.6 (hmod 131) or a1.1.2_01 if you have a modded hmod backport.

This plugin has a critical flaw that chests will reveal their contents if updated. This requires a patch to Hmod to fix!

This is a locked chest plugin. The chests that are locked are stored in a mariadb database. It is recommened to use [3.5.11 of the mariadb connector](https://repo1.maven.org/maven2/org/mariadb/jdbc/mariadb-java-client/3.5.11/mariadb-java-client-3.5.11.jar).

Launch the server using:

Windows

``java -cp "mariadb-java-client-3.5.11.jar;Minecraft_Mod.jar" Main nogui``

Linux

``java -cp "mariadb-java-client-3.5.11.jar:Minecraft_Mod.jar" Main nogui``

Put the appropriate database connection info in CrumbledLC.properties.

Commands:

``/lock`` - Locks a chest, if its a double chest it will lock both.

``/unlock`` - Unlocks a chest, if its a double chest it will unlock both.

``/lock add {player}`` - Gives a player permission to use your chest.

``/lock remove {player}`` - Removes a players permission to your chest.

``/lock info`` - Get the info of a chest.

