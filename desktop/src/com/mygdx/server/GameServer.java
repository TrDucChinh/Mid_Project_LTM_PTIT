package com.mygdx.server;

import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.esotericsoftware.kryonet.Server;
import com.mygdx.network.Network;
import com.mygdx.network.packets.Input;
import com.mygdx.network.packets.InputBroadcast;
import com.mygdx.network.packets.Join;
import com.mygdx.network.packets.RemovePlayer;
import com.mygdx.network.packets.SpawnPlayer;
import com.mygdx.network.packets.Welcome;
import com.mygdx.network.packets.PlaceBomb;
import com.mygdx.network.packets.BombPlaced;
import com.mygdx.entity.components.BombComponent;

import java.io.IOException;
import java.util.*;

public class GameServer {
	private final Server server;
	private final Map<Connection, Integer> connToId = new HashMap<>();
	private final Map<Integer, Connection> idToConn = new HashMap<>();
	private final Map<Integer, SpawnPlayer> players = new HashMap<>();
	private final Set<String> pickedPowerUps = new HashSet<>();
	private int nextId = 1;
	private int nextBombId = 1;
	private final List<float[]> spawns = Arrays.asList(
			new float[]{2.0f, 16.2f},
			new float[]{23.0f, 2.0f},
			new float[]{2.0f, 2.0f},
			new float[]{23.0f, 16.2f}
	);
	private final float[][] colors = new float[][]{
			{1f, 1f, 1f, 1f},
			{1f, 0.2f, 0.2f, 1f},
			{0.2f, 0.8f, 1f, 1f},
			{1f, 0.8f, 0.2f, 1f}
	};

	public GameServer() {
		server = new Server(16384, 8192);
		Network.register(server.getKryo());
		server.addListener(new Listener() {
			@Override
			public void disconnected(Connection connection) {
				Integer id = connToId.remove(connection);
				if (id != null) {
					idToConn.remove(id);
					players.remove(id);
					RemovePlayer rp = new RemovePlayer();
					rp.id = id;
					server.sendToAllTCP(rp);
				}
			}

			@Override
			public void received(Connection connection, Object object) {
				if (object instanceof Join) {
					handleJoin(connection);
				} else if (object instanceof Input) {
					Input in = (Input) object;
					handleInput(connection, in);
				} else if (object instanceof PlaceBomb) {
					PlaceBomb pb = (PlaceBomb) object;
					handlePlaceBomb(connection, pb);
				} else if (object instanceof com.mygdx.network.packets.PowerUpPickupRequest) {
					com.mygdx.network.packets.PowerUpPickupRequest req = (com.mygdx.network.packets.PowerUpPickupRequest) object;
					handlePowerUpPickup(connection, req);
				}
			}
		});
	}

	public void start() throws IOException {
		server.start();
		server.bind(Network.TCP_PORT, Network.UDP_PORT);
		System.out.println("Server started on TCP " + Network.TCP_PORT + " UDP " + Network.UDP_PORT);
	}

	public void stop() {
		server.stop();
	}

	private void handleJoin(Connection connection) {
		int id = nextId++;
		connToId.put(connection, id);
		idToConn.put(id, connection);

		Welcome welcome = new Welcome();
		welcome.yourId = id;
		connection.sendTCP(welcome);

		// Send existing players to the new client
		for (SpawnPlayer sp : players.values()) {
			connection.sendTCP(sp);
		}

		// Create and broadcast the new player
		SpawnPlayer sp = new SpawnPlayer();
		sp.id = id;
		float[] pos = spawns.get((id - 1) % spawns.size());
		sp.x = pos[0];
		sp.y = pos[1];
		float[] c = colors[(id - 1) % colors.length];
		sp.r = c[0]; sp.g = c[1]; sp.b = c[2]; sp.a = c[3];
		players.put(id, sp);
		server.sendToAllTCP(sp);
	}

	private void handleInput(Connection connection, Input in) {
		Integer id = connToId.get(connection);
		if (id == null || id != in.id) {
			return;
		}
		InputBroadcast ib = new InputBroadcast();
		ib.id = in.id;
		ib.up = in.up;
		ib.down = in.down;
		ib.left = in.left;
		ib.right = in.right;
		ib.placeBomb = in.placeBomb;
		// broadcast to all except sender
		for (Map.Entry<Integer, Connection> entry : idToConn.entrySet()) {
			if (entry.getKey() == in.id) continue;
			entry.getValue().sendUDP(ib);
		}
	}

	private void handlePlaceBomb(Connection connection, PlaceBomb pb) {
		Integer id = connToId.get(connection);
		if (id == null || id != pb.ownerId) {
			return;
		}
		BombPlaced bp = new BombPlaced();
		bp.bombId = nextBombId++;
		bp.ownerId = pb.ownerId;
		bp.x = pb.x;
		bp.y = pb.y;
		bp.range = pb.range;
		bp.time = BombComponent.bombTime;
		server.sendToAllTCP(bp);
	}

	private void handlePowerUpPickup(Connection connection, com.mygdx.network.packets.PowerUpPickupRequest req) {
		Integer id = connToId.get(connection);
		if (id == null || id != req.pickerId) {
			return;
		}
		String key = ((int)(req.x * 100)) + ":" + ((int)(req.y * 100));
		if (pickedPowerUps.contains(key)) {
			return;
		}
		pickedPowerUps.add(key);
		com.mygdx.network.packets.PowerUpPicked picked = new com.mygdx.network.packets.PowerUpPicked();
		picked.pickerId = req.pickerId;
		picked.x = req.x;
		picked.y = req.y;
		picked.type = req.type;
		server.sendToAllTCP(picked);
	}
}


