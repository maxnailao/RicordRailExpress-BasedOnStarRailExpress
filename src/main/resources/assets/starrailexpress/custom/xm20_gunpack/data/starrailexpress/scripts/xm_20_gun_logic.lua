-- XM-20 栓动狙击步枪服务端逻辑脚本：2 发弹匣式换弹（膛内 1 发 + 弹匣 1 发，总计严格 2 发上限）+ 手动拉栓。
local M = {}

function M.shoot(api)
    api:shootOnce(api:isShootingNeedConsumeAmmo())
end

function M.start_bolt(api)
    return true
end

function M.tick_bolt(api)
    local params = api:getScriptParams()
    local total_bolt_time = params.bolt_time * 1000
    local bolt_feed_time = params.bolt_feed_time * 1000
    if (total_bolt_time == nil or bolt_feed_time == nil) then
        return false
    end
    local bolt_time = api:getBoltTime()
    if (bolt_time < bolt_feed_time) then
        return true
    else
        if (not api:hasAmmoInBarrel()) then
            if (api:removeAmmoFromMagazine(1) ~= 0) then
                api:setAmmoInBarrel(true)
            end
        end
        return bolt_time < total_bolt_time
    end
end

function M.start_reload(api)
    local params = api:getScriptParams()
    local max_total = params.max_total_ammo or 2
    local has_barrel = api:hasAmmoInBarrel()
    local current_total = api:getAmmoCountInMagazine() + (has_barrel and 1 or 0)
    local needed = max_total - current_total
    if (needed <= 0) then
        return false
    end
    local cache = {
        is_tactical = has_barrel,
        needed = needed,
        fed = false,
    }
    api:cacheScriptData(cache)
    return true
end

function M.tick_reload(api)
    local params = api:getScriptParams()
    local cache = api:getCachedScriptData()
    if (params == nil or cache == nil) then
        return NOT_RELOADING, -1
    end

    local feed_time = (cache.is_tactical and params.tactical_feed or params.empty_feed) * 1000
    local total_time = (cache.is_tactical and params.tactical_cooldown or params.empty_cooldown) * 1000
    local reload_time = api:getReloadTime()

    if (reload_time < feed_time) then
        if (cache.is_tactical) then
            return TACTICAL_RELOAD_FEEDING, feed_time - reload_time
        else
            return EMPTY_RELOAD_FEEDING, feed_time - reload_time
        end
    end

    if (not cache.fed) then
        local to_load = cache.needed
        local consumed = api:isReloadingNeedConsumeAmmo() and api:consumeAmmoFromPlayer(to_load) or to_load
        if (consumed > 0) then
            if (not api:hasAmmoInBarrel()) then
                api:setAmmoInBarrel(true)
                consumed = consumed - 1
            end
            if (consumed > 0) then
                api:putAmmoInMagazine(consumed)
            end
        end
        cache.fed = true
        api:cacheScriptData(cache)
    end

    if (reload_time < total_time) then
        if (cache.is_tactical) then
            return TACTICAL_RELOAD_FINISHING, total_time - reload_time
        else
            return EMPTY_RELOAD_FINISHING, total_time - reload_time
        end
    end

    return NOT_RELOADING, -1
end

function M.interrupt_reload(api)
    -- 弹匣换弹不中途打断
end

return M
