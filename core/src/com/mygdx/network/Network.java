package com.mygdx.network;

import com.esotericsoftware.kryo.Kryo;
import com.mygdx.network.packets.Input;
import com.mygdx.network.packets.InputBroadcast;
import com.mygdx.network.packets.Join;
import com.mygdx.network.packets.RemovePlayer;
import com.mygdx.network.packets.SpawnPlayer;
import com.mygdx.network.packets.Welcome;
import com.mygdx.network.packets.PlaceBomb;
import com.mygdx.network.packets.BombPlaced;
import com.mygdx.network.packets.PowerUpPickupRequest;
import com.mygdx.network.packets.PowerUpPicked;
import com.mygdx.network.packets.StartGame;
import com.mygdx.network.packets.PlayerTransform;
import com.mygdx.network.packets.GameOver;

public final class Network {
	public static final int TCP_PORT = 54555;
	public static final int UDP_PORT = 54777;

	private Network() {}

	public static void register(Kryo kryo) {
		kryo.register(Join.class);
		kryo.register(Welcome.class);
		kryo.register(SpawnPlayer.class);
		kryo.register(RemovePlayer.class);
		kryo.register(Input.class);
		kryo.register(InputBroadcast.class);
		kryo.register(PlaceBomb.class);
		kryo.register(BombPlaced.class);
		kryo.register(PowerUpPickupRequest.class);
		kryo.register(PowerUpPicked.class);
		kryo.register(StartGame.class);
		kryo.register(PlayerTransform.class);
		kryo.register(GameOver.class);
	}
}


