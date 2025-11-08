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
import com.mygdx.network.packets.StartGame;

import java.io.IOException;
import java.util.*;

public class GameServer {
	private final Server server;
	private final Map<Connection, Integer> connToId = new HashMap<>();
	private final Map<Integer, Connection> idToConn = new HashMap<>();
	private final Map<Integer, SpawnPlayer> players = new HashMap<>();
	private final Map<Integer, Integer> playerToRoom = new HashMap<>();
	private final Map<Integer, List<Integer>> roomToPlayers = new HashMap<>();
	private final Set<String> pickedPowerUps = new HashSet<>();
	private int nextId = 1;
	private int nextBombId = 1;
	private int nextRoomId = 1;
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
					Integer roomId = playerToRoom.remove(id);
					if (roomId != null) {
						List<Integer> lst = roomToPlayers.get(roomId);
						if (lst != null) {
							lst.remove((Object) id);
							RemovePlayer rp = new RemovePlayer();
							rp.id = id;
							sendToRoomTCP(roomId, rp);
							// If one player remains in the room, declare them the winner
							if (lst.size() == 1) {
								int winnerId = lst.get(0);
								com.mygdx.network.packets.GameOver go = new com.mygdx.network.packets.GameOver();
								go.roomId = roomId;
								go.text = "Player " + winnerId + " Won";
								SpawnPlayer sp = players.get(winnerId);
								if (sp != null) {
									go.r = sp.r; go.g = sp.g; go.b = sp.b; go.a = 1.0f;
								} else {
									go.r = 1f; go.g = 1f; go.b = 1f; go.a = 1f;
								}
								sendToRoomTCP(roomId, go);
							}
							if (lst.isEmpty()) {
								roomToPlayers.remove(roomId);
							}
						}
					}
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
				} else if (object instanceof com.mygdx.network.packets.PlayerTransform) {
					handleTransform(connection, (com.mygdx.network.packets.PlayerTransform) object);
				} else if (object instanceof com.mygdx.network.packets.GameOver) {
					handleGameOver(connection, (com.mygdx.network.packets.GameOver) object);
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

		// Assign to a room (2 players per room)
		int roomId = findOrCreateRoom();
		playerToRoom.put(id, roomId);

		// Prepare spawn data and store (position will be assigned when room is full)
		SpawnPlayer sp = new SpawnPlayer();
		sp.id = id;
		float[] c = colors[(id - 1) % colors.length];
		sp.r = c[0]; sp.g = c[1]; sp.b = c[2]; sp.a = c[3];
		players.put(id, sp);

		// Add to room and start when full
		roomToPlayers.computeIfAbsent(roomId, k -> new ArrayList<>()).add(id);
		List<Integer> roomPlayers = roomToPlayers.get(roomId);
		if (roomPlayers.size() == 2) {
			StartGame sg = new StartGame();
			sg.roomId = roomId;
			// pick two distinct corners randomly
			java.util.Random rng = new java.util.Random();
			int idx1 = rng.nextInt(spawns.size());
			int idx2 = rng.nextInt(spawns.size());
			while (idx2 == idx1) idx2 = rng.nextInt(spawns.size());

			// assign positions
			int pidA = roomPlayers.get(0);
			int pidB = roomPlayers.get(1);
			SpawnPlayer sA = players.get(pidA);
			SpawnPlayer sB = players.get(pidB);
			float[] p1 = spawns.get(idx1);
			float[] p2 = spawns.get(idx2);
			sA.x = p1[0]; sA.y = p1[1];
			sB.x = p2[0]; sB.y = p2[1];

			// notify room start and send spawn info
			sendToRoomTCP(roomId, sg);
			sendToRoomTCP(roomId, sA);
			sendToRoomTCP(roomId, sB);
		}
	}

	private void handleInput(Connection connection, Input in) {
		Integer id = connToId.get(connection);
		if (id == null || id != in.id) {
			return;
		}
		Integer roomId = playerToRoom.get(id);
		if (roomId == null) return;
		InputBroadcast ib = new InputBroadcast();
		ib.id = in.id;
		ib.up = in.up;
		ib.down = in.down;
		ib.left = in.left;
		ib.right = in.right;
		ib.placeBomb = in.placeBomb;
		sendToRoomUDPExcept(roomId, in.id, ib);
	}

	private void handlePlaceBomb(Connection connection, PlaceBomb pb) {
		Integer id = connToId.get(connection);
		if (id == null || id != pb.ownerId) {
			return;
		}
		Integer roomId = playerToRoom.get(id);
		if (roomId == null) return;
		BombPlaced bp = new BombPlaced();
		bp.bombId = nextBombId++;
		bp.ownerId = pb.ownerId;
		bp.x = pb.x;
		bp.y = pb.y;
		bp.range = pb.range;
		bp.time = BombComponent.bombTime;
		sendToRoomTCP(roomId, bp);
	}

	private void handlePowerUpPickup(Connection connection, com.mygdx.network.packets.PowerUpPickupRequest req) {
		Integer id = connToId.get(connection);
		if (id == null || id != req.pickerId) {
			return;
		}
		Integer roomId = playerToRoom.get(id);
		if (roomId == null) return;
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
		sendToRoomTCP(roomId, picked);
	}

	private int findOrCreateRoom() {
		for (Map.Entry<Integer, List<Integer>> e : roomToPlayers.entrySet()) {
			if (e.getValue().size() < 2) return e.getKey();
		}
		return nextRoomId++;
	}

	private void sendToRoomTCP(int roomId, Object msg) {
		List<Integer> ids = roomToPlayers.get(roomId);
		if (ids == null) return;
		for (int pid : ids) {
			Connection c = idToConn.get(pid);
			if (c != null) c.sendTCP(msg);
		}
	}

	private void sendToRoomUDPExcept(int roomId, int exceptId, Object msg) {
		List<Integer> ids = roomToPlayers.get(roomId);
		if (ids == null) return;
		for (int pid : ids) {
			if (pid == exceptId) continue;
			Connection c = idToConn.get(pid);
			if (c != null) c.sendUDP(msg);
		}
	}

	private void handleTransform(Connection connection, com.mygdx.network.packets.PlayerTransform pt) {
		Integer id = connToId.get(connection);
		if (id == null || id != pt.id) return;
		Integer roomId = playerToRoom.get(id);
		if (roomId == null) return;
		sendToRoomUDPExcept(roomId, id, pt);
	}

	private void handleGameOver(Connection connection, com.mygdx.network.packets.GameOver go) {
		Integer id = connToId.get(connection);
		if (id == null) return;
		Integer roomId = playerToRoom.get(id);
		if (roomId == null || roomId != go.roomId) return;
		sendToRoomTCP(roomId, go);
	}
}


