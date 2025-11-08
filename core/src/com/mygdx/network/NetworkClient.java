package com.mygdx.network;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.esotericsoftware.kryonet.Client;
import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.mygdx.entity.Mappers;
import com.mygdx.entity.components.PlayerComponent;
import com.mygdx.entity.components.StateComponent;
import com.mygdx.entity.components.TextureComponent;
import com.mygdx.entity.systems.BombSystem;
import com.mygdx.entity.systems.PlayerSystem;
import com.mygdx.factory.BodyFactory;

import com.mygdx.network.packets.InputBroadcast;
import com.mygdx.network.packets.Join;
import com.mygdx.network.packets.PlaceBomb;
import com.mygdx.network.packets.BombPlaced;
import com.mygdx.network.packets.PowerUpPicked;
import com.mygdx.network.packets.PowerUpPickupRequest;
import com.mygdx.network.packets.PlayerTransform;
import com.mygdx.network.packets.GameOver;
import com.mygdx.network.packets.RemovePlayer;
import com.mygdx.network.packets.SpawnPlayer;
import com.mygdx.network.packets.Welcome;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

public class NetworkClient {
	private final Client client;
	private final Engine engine;
	private final TextureAtlas atlas;
	private final BodyFactory bodyFactory;
	private final Map<Integer, Entity> playerById = new HashMap<>();
	public int myId = -1;
	public int roomId = -1;

	public NetworkClient(Engine engine, TextureAtlas atlas, BodyFactory bodyFactory) {
		this.engine = engine;
		this.atlas = atlas;
		this.bodyFactory = bodyFactory;
		this.client = new Client(16384, 8192);
		Network.register(client.getKryo());
		client.addListener(new Listener.ThreadedListener(new Listener() {
			@Override
			public void received(Connection connection, Object object) {
				if (object instanceof Welcome) {
					Welcome w = (Welcome) object;
					myId = w.yourId;
				} else if (object instanceof com.mygdx.network.packets.StartGame) {
					com.mygdx.network.packets.StartGame sg = (com.mygdx.network.packets.StartGame) object;
					roomId = sg.roomId;
				} else if (object instanceof SpawnPlayer) {
					SpawnPlayer sp = (SpawnPlayer) object;
					handleSpawn(sp);
				} else if (object instanceof RemovePlayer) {
					RemovePlayer rp = (RemovePlayer) object;
					handleRemove(rp.id);
				} else if (object instanceof InputBroadcast) {
					InputBroadcast ib = (InputBroadcast) object;
					handleInput(ib);
				} else if (object instanceof BombPlaced) {
					BombPlaced bp = (BombPlaced) object;
					handleBombPlaced(bp);
				} else if (object instanceof PowerUpPicked) {
					PowerUpPicked pp = (PowerUpPicked) object;
					handlePowerUpPicked(pp);
				} else if (object instanceof PlayerTransform) {
					PlayerTransform pt = (PlayerTransform) object;
					handleTransform(pt);
				} else if (object instanceof GameOver) {
					GameOver go = (GameOver) object;
					handleGameOver(go);
				}
			}
		}));
	}

	public void start(String host) throws IOException {
		client.start();
		client.connect(5000, host, Network.TCP_PORT, Network.UDP_PORT);
		Join join = new Join();
		join.name = "Player";
		client.sendTCP(join);
	}

	public void stop() {
		client.stop();
	}

	public void sendInput(boolean up, boolean down, boolean left, boolean right, boolean placeBomb) {
		if (myId <= 0) return;
        com.mygdx.network.packets.Input input = new com.mygdx.network.packets.Input();
		input.id = myId;
		input.up = up;
		input.down = down;
		input.left = left;
		input.right = right;
		input.placeBomb = placeBomb;
		client.sendUDP(input);
	}

	public void sendPlaceBomb(float x, float y, int range) {
		if (myId <= 0) return;
		PlaceBomb pb = new PlaceBomb();
		pb.ownerId = myId;
		pb.x = x;
		pb.y = y;
		pb.range = range;
		client.sendTCP(pb);
	}

	private void handleSpawn(SpawnPlayer sp) {
		Gdx.app.postRunnable(() -> {
			Entity existing = playerById.get(sp.id);
			if (existing != null) return;
			PlayerSystem ps = engine.getSystem(PlayerSystem.class);
			Entity e = ps.createPlayer(sp.x, sp.y);
			Mappers.playerMapper.get(e).ID = sp.id;
			if (sp.id == myId) {
				// Online: everyone uses WASD + SPACE on their own client
				Mappers.controlsMapper.get(e).setControls(Input.Keys.W, Input.Keys.S, Input.Keys.A, Input.Keys.D, Input.Keys.SPACE);
			}
			TextureComponent texture = Mappers.textureMapper.get(e);
			texture.color.set(new Color(sp.r, sp.g, sp.b, sp.a));
			playerById.put(sp.id, e);
		});
	}

	private void handleRemove(int id) {
		Gdx.app.postRunnable(() -> {
			Entity e = playerById.remove(id);
			if (e != null) {
				engine.removeEntity(e);
			}
		});
	}

	private void handleInput(InputBroadcast ib) {
		if (ib.id == myId) return;
		Entity e = playerById.get(ib.id);
		if (e == null) return;
		Gdx.app.postRunnable(() -> {
			StateComponent state = Mappers.stateMapper.get(e);
			if (state == null) return;
			state.upPressed = ib.up;
			state.downPressed = ib.down;
			state.leftPressed = ib.left;
			state.rightPressed = ib.right;
			if (ib.placeBomb) {
				state.placeBombJustPressed = true;
			}
		});
	}

	public void sendTransform(float x, float y, float vx, float vy) {
		if (myId <= 0) return;
		PlayerTransform pt = new PlayerTransform();
		pt.id = myId;
		pt.x = x; pt.y = y;
		pt.vx = vx; pt.vy = vy;
		client.sendUDP(pt);
	}

	public void sendPowerUpPickup(PowerUpPickupRequest req) {
		client.sendTCP(req);
	}

	public void sendGameOver(String text, com.badlogic.gdx.graphics.Color color) {
		GameOver go = new GameOver();
		go.roomId = roomId;
		go.text = text;
		go.r = color.r; go.g = color.g; go.b = color.b; go.a = 1.0f;
		client.sendTCP(go);
	}

	private void handleBombPlaced(BombPlaced bp) {
		Gdx.app.postRunnable(() -> {
			Entity owner = playerById.get(bp.ownerId);
			if (owner == null) return;
			// create bomb entity with owner
			engine.getSystem(BombSystem.class).createBomb(bp.x, bp.y, owner);
			// decrement bombs on all clients for consistency
			com.mygdx.entity.components.StatsComponent stats = Mappers.statsMapper.get(owner);
			if (stats != null) {
				stats.bombs = Math.max(0, stats.bombs - 1);
			}
		});
	}

	private void handlePowerUpPicked(PowerUpPicked pp) {
		Gdx.app.postRunnable(() -> {
			// find power-up entity by position
			com.badlogic.ashley.core.Family fam = com.badlogic.ashley.core.Family.all(com.mygdx.entity.components.PowerUpComponent.class).get();
			for (Entity e : engine.getEntitiesFor(fam)) {
				com.mygdx.entity.components.TransformComponent t = Mappers.transformMapper.get(e);
				if (Math.abs(t.position.x - pp.x) < 0.01f && Math.abs(t.position.y - pp.y) < 0.01f) {
					// apply stats to picker
					Entity picker = playerById.get(pp.pickerId);
					if (picker != null) {
						com.mygdx.entity.components.StatsComponent stats = Mappers.statsMapper.get(picker);
						if (stats != null) {
							switch (pp.type) {
								case com.mygdx.entity.components.PowerUpComponent.bombPowerUp:
									stats.bombs++; break;
								case com.mygdx.entity.components.PowerUpComponent.speedPowerUp:
									if (stats.movementSpeed < 15.0f) stats.movementSpeed += 1.0f; break;
								case com.mygdx.entity.components.PowerUpComponent.damagePowerUp:
									stats.bombPower++; break;
								case com.mygdx.entity.components.PowerUpComponent.kickPowerUp:
									stats.canMoveBombs = true; break;
								case com.mygdx.entity.components.PowerUpComponent.hpPowerUp:
									stats.HP++; break;
								case com.mygdx.entity.components.PowerUpComponent.godModePowerUp:
									stats.resetGodModeCountDown();
									stats.afterHit = true;
									stats.gotHit = true;
									break;
							}
						}
					}
					// remove power-up
					Mappers.powerUpMapper.get(e).time = 0.0f;
					break;
				}
			}
		});
	}

	private void handleTransform(PlayerTransform pt) {
		if (pt.id == myId) return;
		Entity e = playerById.get(pt.id);
		if (e == null) return;
		Gdx.app.postRunnable(() -> {
			com.mygdx.entity.components.BodyComponent body = Mappers.bodyMapper.get(e);
			if (body != null && body.body != null) {
				body.body.setTransform(pt.x, pt.y, 0f);
				body.body.setLinearVelocity(pt.vx, pt.vy);
			} else {
				com.mygdx.entity.components.TransformComponent t = Mappers.transformMapper.get(e);
				t.position.set(pt.x, pt.y, t.position.z);
			}
		});
	}

	private void handleGameOver(GameOver go) {
		Gdx.app.postRunnable(() -> {
			com.mygdx.game.BomberMan.ENDTEXT = go.text;
			com.mygdx.game.BomberMan.endColor = new com.badlogic.gdx.graphics.Color(go.r, go.g, go.b, go.a);
			com.mygdx.game.BomberMan.END = true;
		});
	}
}


