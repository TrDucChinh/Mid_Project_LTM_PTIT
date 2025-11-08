package com.mygdx.entity.systems;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.systems.IteratingSystem;
import com.badlogic.gdx.Gdx;
import com.mygdx.entity.Mappers;
import com.mygdx.entity.components.ControlsComponent;
import com.mygdx.entity.components.StateComponent;

public class PlayerControlSystem extends IteratingSystem {

    public PlayerControlSystem(){
        super(Family.all(ControlsComponent.class).get());
    }

    @Override
    protected void processEntity(Entity entity, float deltaTime) {
        ControlsComponent controls = Mappers.controlsMapper.get(entity);
        StateComponent state = Mappers.stateMapper.get(entity);
        // Only drive state from keyboard if keys are assigned (>0). This avoids
        // overriding network-driven state for remote players (which have 0 keys).
        if(controls.UP > 0){
            state.upPressed = Gdx.input.isKeyPressed(controls.UP);
        }
        if(controls.DOWN > 0){
            state.downPressed = Gdx.input.isKeyPressed(controls.DOWN);
        }
        if(controls.LEFT > 0){
            state.leftPressed = Gdx.input.isKeyPressed(controls.LEFT);
        }
        if(controls.RIGHT > 0){
            state.rightPressed = Gdx.input.isKeyPressed(controls.RIGHT);
        }
        if(controls.PLACE_BOMB > 0){
            state.placeBombJustPressed = Gdx.input.isKeyJustPressed(controls.PLACE_BOMB);
        }
    }
}
