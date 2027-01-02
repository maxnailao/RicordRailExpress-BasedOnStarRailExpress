-- XM-20 客户端动画状态机：弹匣式换弹（reload_tactical / reload_empty）+ 每次射击后必播拉栓抛壳动画（含最后一发空仓）。
local default = require("tacz_manual_action_state_machine")
local STATIC_TRACK_LINE = default.STATIC_TRACK_LINE
local GUN_KICK_TRACK_LINE = default.GUN_KICK_TRACK_LINE
local MAIN_TRACK = default.MAIN_TRACK
local main_track_states = default.main_track_states

local idle_state = setmetatable({
    pending_last_bolt_time = -1,
}, { __index = main_track_states.idle })

local bolt_state = setmetatable({}, { __index = main_track_states.bolt })
local gun_kick_state = setmetatable({}, { __index = default.gun_kick_state })

local function start_reload_animation(context)
    local track = context:getTrack(STATIC_TRACK_LINE, MAIN_TRACK)
    if (context:hasBulletInBarrel()) then
        context:runAnimation("reload_tactical", track, false, PLAY_ONCE_STOP, 0.2)
    else
        context:runAnimation("reload_empty", track, false, PLAY_ONCE_STOP, 0.2)
    end
end

function gun_kick_state.transition(this, context, input)
    if (input == INPUT_SHOOT) then
        local track = context:findIdleTrack(GUN_KICK_TRACK_LINE, false)
        context:runAnimation("shoot", track, true, PLAY_ONCE_STOP, 0)
    end
    return nil
end

function idle_state.transition(this, context, input)
    if (input == INPUT_SHOOT) then
        -- 弹匣已空（最后一发）时，TaCZ 原生 LocalPlayerBolt 不会发 INPUT_BOLT；
        -- 这里自动排程 260ms 后触发拉栓退壳动画，保证每一发射击后都有完整拉栓动作。
        if (context:getAmmoCount() <= 0) then
            idle_state.pending_last_bolt_time = context:getCurrentTimestamp() + 260
        else
            idle_state.pending_last_bolt_time = -1
        end
        return this.main_track_states.idle
    end
    if (input == INPUT_BOLT or input == this.INPUT_LAST_SHOT_BOLT) then
        idle_state.pending_last_bolt_time = -1
        context:runAnimation("bolt", context:getTrack(STATIC_TRACK_LINE, MAIN_TRACK), false, PLAY_ONCE_STOP, 0.15)
        return this.main_track_states.bolt
    end
    if (input == INPUT_RELOAD) then
        idle_state.pending_last_bolt_time = -1
        start_reload_animation(context)
        return this.main_track_states.idle
    end
    if (input == INPUT_INSPECT) then
        idle_state.pending_last_bolt_time = -1
        context:runAnimation("inspect", context:getTrack(STATIC_TRACK_LINE, MAIN_TRACK), false, PLAY_ONCE_STOP, 0.2)
        return this.main_track_states.inspect
    end
    if (input == INPUT_PUT_AWAY or input == INPUT_DRAW) then
        idle_state.pending_last_bolt_time = -1
    end
    return main_track_states.idle.transition(this, context, input)
end

function idle_state.update(this, context)
    context:setShouldHideCrossHair(true)
    if (idle_state.pending_last_bolt_time ~= -1
            and context:getCurrentTimestamp() >= idle_state.pending_last_bolt_time) then
        idle_state.pending_last_bolt_time = -1
        context:trigger(this.INPUT_LAST_SHOT_BOLT)
    end
end

function bolt_state.transition(this, context, input)
    if (input == INPUT_RELOAD) then
        idle_state.pending_last_bolt_time = -1
        start_reload_animation(context)
        return this.main_track_states.idle
    end
    return main_track_states.bolt.transition(this, context, input)
end

local M = setmetatable({
    main_track_states = setmetatable({
        idle = idle_state,
        bolt = bolt_state,
    }, { __index = main_track_states }),
    INPUT_LAST_SHOT_BOLT = "xm20_last_shot_bolt",
    gun_kick_state = gun_kick_state,
}, { __index = default })

function M:initialize(context)
    default.initialize(self, context)
    context:setShouldHideCrossHair(true)
    self.main_track_states.idle.pending_last_bolt_time = -1
end

return M
