-- Some Java entry points (e.g. MapObjects) require a concrete LuaClosure.
-- Capture each delegate separately and let the owning Lua state retain it.
function WrenchClosure(callback)
    return function(...)
        return callback(...)
    end
end
