package com.mygdx.network;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.gdx.utils.TimeUtils;
import com.mygdx.entity.Mappers;
import com.mygdx.entity.components.PlayerComponent;
import com.mygdx.entity.components.StateComponent;

public class NetworkSyncSystem extends EntitySystem {
	private final NetworkClient client;
	private final Engine engine;
	private long lastSentNanos = 0L;
	private final long sendIntervalNanos;

	public NetworkSyncSystem(Engine engine, NetworkClient client, float sendRatePerSecond) {
		this.engine = engine;
		this.client = client;
		this.sendIntervalNanos = (long)(1_000_000_000L / Math.max(1f, sendRatePerSecond));
		setProcessing(true);
	}

	@Override
	public void update(float deltaTime) {
		long now = TimeUtils.nanoTime();
		if (now - lastSentNanos < sendIntervalNanos) return;
		lastSentNanos = now;

		if (client.myId <= 0) return;

		for (Entity e : engine.getEntitiesFor(Family.all(PlayerComponent.class, StateComponent.class).get())) {
			PlayerComponent pc = Mappers.playerMapper.get(e);
			if (pc.ID != client.myId) continue;
			StateComponent sc = Mappers.stateMapper.get(e);
			client.sendInput(sc.upPressed, sc.downPressed, sc.leftPressed, sc.rightPressed, sc.placeBombJustPressed);
			// Also send position snapshots for correction
			com.mygdx.entity.components.BodyComponent body = Mappers.bodyMapper.get(e);
			if (body != null && body.body != null) {
				client.sendTransform(body.body.getPosition().x, body.body.getPosition().y,
						body.body.getLinearVelocity().x, body.body.getLinearVelocity().y);
			}
			break;
		}
	}
}


