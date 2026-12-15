# Airflow (Fabric, Minecraft 26.2+)
Client-side mod for Hypixel SkyBlock. Type /airflow in game to open the menu.

## Get the .jar
Option A (no install): create a GitHub repo, upload this folder, open the Actions tab, run "Build jar",
download the "airflow-jar" artifact. Put the jar in .minecraft/mods next to Fabric API.
Option B (local): install JDK 25 and Gradle 9.5.1, run `gradle build` here. Jar is in build/libs/airflow-0.1.0.jar.

## Setup
- Fusion recipes: config/airflow/fusion_recipes.json (or set recipesUrl in config.json).
  [{"output":"SHARD_X","outputQty":1,"a":"SHARD_A","aQty":2,"b":"SHARD_B","bQty":1}]  (Bazaar product IDs)
- Archfiend tracker: set rollCost and the regexes in config/airflow/config.json.
  Turn on "Debug chat logging" in Settings and check latest.log to match the real chat lines.
