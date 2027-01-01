# CrumbledLC

<<<<<<< HEAD
This version is for b1.1_01 (hmod 136) to b1.5 (CanaryMod b6)
=======
This version is for b1.6.6 (CanaryMod b7) and higher (Untested)
>>>>>>> 1d5ab8d2b4fb1038e8f9f91389e47ff9e537b32b

This is a locked chest plugin. The chests that are locked are stored in a mariadb database. It is recommened to use [3.5.11 of the mariadb connector](https://repo1.maven.org/maven2/org/mariadb/jdbc/mariadb-java-client/3.5.11/mariadb-java-client-3.5.11.jar).

Launch the server using:

Windows

<<<<<<< HEAD
``java -cp "mariadb-java-client-3.5.11.jar;Minecraft_Mod.jar" Main nogui``

Linux

``java -cp "mariadb-java-client-3.5.11.jar:Minecraft_Mod.jar" Main nogui``
=======
``java -cp "mariadb-java-client-3.5.11.jar;CanaryMod.jar" Main nogui``

Linux

``java -cp "mariadb-java-client-3.5.11.jar:CanaryMod.jar" Main nogui``
>>>>>>> 1d5ab8d2b4fb1038e8f9f91389e47ff9e537b32b

Put the appropriate database connection info in CrumbledLC.properties.

Commands:

``/lock`` - Locks a chest, if its a double chest it will lock both.

``/unlock`` - Unlocks a chest, if its a double chest it will unlock both.

``/lock add {player}`` - Gives a player permission to use your chest.

``/lock remove {player}`` - Removes a players permission to your chest.

``/lock info`` - Get the info of a chest.

