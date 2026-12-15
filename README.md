# Airflow (Fabric, Minecraft 26.2+)
Client-side mod for Hypixel SkyBlock.

- `/airflow` opens the menu, `/airflow move` lets you drag the tracker box.
- High Class Archfiend Helmet tracker: counts "JACKPOT! ... DOUBLED" and "WOMP WOMP! ... DELETED" chat lines,
  prices items (Bazaar sell offer, otherwise Auction House lowest BIN) and shows profit/loss.
- Fusion flip lists (buy order and insta buy): every shard recipe is priced from the Bazaar and ranked by
  profit per hour, limited by how much the market actually buys and sells (weekly Bazaar volume).

## Build the jar
Upload this folder to a GitHub repo, open Actions > "Build jar" > Run workflow, then download the "airflow-jar" artifact.

## Setup
- Config: config/airflow/config.json (min item value, rows, lowest BIN URL, tax...).
- Fusion recipes are bundled and refreshed from skyshards.com every 12 hours (config: fusionDataUrl).
  Recipe data: SkyShards by Campion (MIT), see assets/airflow/SKYSHARDS_LICENSE.txt.
- Prices: Hypixel Bazaar + item list (official API), Auction House lowest BIN from api.eliteskyblock.com (config: lowestBinUrl).
