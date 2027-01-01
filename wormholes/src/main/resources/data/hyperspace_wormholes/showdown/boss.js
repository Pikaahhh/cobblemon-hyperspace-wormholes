// Runs inside Showdown and changes parts of its battles. ShowdownPool calls the functions in the return at the end.
//
// Every trainer has their own battle against the boss. A pool is the HP and stat stages that its copies in all of them share.
// The battles also take turns. go() holds a turn once everyone's picked, then step() plays one action at a time from all of them.
//
// What gets added to a battle:
//   hwPool          id of the boss's pool
//   hwHeld          the turn is waiting for step()
//   hwFree          the turn runs by itself, for waves
//   hwSpread        the boss's move is hitting more than one trainer
//   hwError         what went wrong in here, until Java asks for it
//   hwWild          the boss's side, if the sides are uneven
//   hwAway          the boss while a wave has its place
//   hwWaveWrapped   already checks for fainted wave Pokemon between actions
// And to a Pokemon:
//   hwBoss, hwWave  id of the pool it shares
//   hwOwnMoves      the moves it came with
//   hwBan           its banned moves are already blocked
globalThis.hwBoss ??= (function () {
  const STATS = ['atk', 'def', 'spa', 'spd', 'spe', 'accuracy', 'evasion'];
  const pools = new Map();
  const members = new Map();
  const clamp = (value, min, max) => Math.max(min, Math.min(max, value));
  const battleOf = id => battleMap.get(id)?.battle;
  const battles = id => [...battleMap].map(([bid, stream]) => [bid, stream.battle]).filter(([, b]) => b?.hwPool === id);
  const bossOf = b => b.sides.flatMap(side => side.pokemon).find(p => p.hwBoss);
  const stateOf = b => {
    if (b.ended) return 'ended';
    if (!b.midTurn) return 'idle';
    if (!b.hwHeld) return 'wait';
    return b.queue.peek() ? 'held' : 'done';
  };
  const stagesOf = pool => STATS.map(k => pool.boosts[k]).join(',');
  // An error in here would break the whole battle. Java asks for it later instead
  const attempt = (b, act) => {
    try { act(); } catch (e) { b.hwError = String(e?.stack || e); }
  };

  const fillMoveSlots = (b, p, pool) => {
    const ids = new Set(pool.moves.length ? pool.moves : p.hwOwnMoves);
    if (pool.extraMove) ids.add(pool.extraMove);
    const slots = [...ids].map(id => b.dex.moves.get(id)).filter(m => m.exists).map(m => {
      const pp = Math.max(99, m.pp || 1);
      return { move: m.name, id: m.id, pp, maxpp: pp, target: m.target, disabled: false, disabledSource: '', used: false };
    });
    if (!slots.length) return;
    p.baseMoveSlots = slots;
    p.moveSlots = slots.slice();
  };
  const updateMoves = id => {
    for (const [, b] of battles(id)) fillMoveSlots(b, bossOf(b), pools.get(id));
  };
  const blockBanned = (p, pool) => {
    if (p.hwBan) return;
    p.hwBan = true;
    const getMoves = p.getMoves;
    p.getMoves = function () {
      const moves = getMoves.apply(this, arguments);
      for (const m of moves) {
        const blocked = pool.banned.has(m.id) || p.battle.dex.moves.get(m.id).ohko;
        if (blocked) Object.assign(m, { disabled: true, disabledSource: 'boss' });
      }
      return moves.every(m => m.disabled) ? [] : moves;
    };
  };

  const changeBattle = (b, pool) => {
    const { go, actions } = b;
    const spread = actions.trySpreadMoveHit;
    actions.trySpreadMoveHit = function (targets, pokemon, move) {
      if (b.hwSpread && pokemon.hwBoss && move.category !== 'Status') move.spreadHit = true;
      return spread.apply(this, arguments);
    };
    actions.hitStepAccuracy = function (targets, pokemon, move) {
      if (!move.ohko || pokemon.hwBoss) return Object.getPrototypeOf(this).hitStepAccuracy.apply(this, arguments);
      for (const target of targets) b.add('-immune', target, '[ohko]');
      return targets.map(() => false);
    };
    // It only holds the Z-Crystal while Showdown checks for a Z-Move
    for (const name of ['canZMove', 'getZMove', 'getActiveZMove']) {
      const real = actions[name];
      actions[name] = function (...args) {
        const p = args.find(arg => arg?.hwBoss);
        if (!p || !pool.zItem) return real.apply(this, args);
        const item = p.item;
        const used = p.side.zMoveUsed;
        p.item = pool.zItem;
        p.side.zMoveUsed = false;
        try {
          return real.apply(this, args);
        } finally {
          p.item = item;
          p.side.zMoveUsed ||= used;
        }
      };
    }
    b.go = function () {
      if (b.turn < 1 || b.ended || b.hwFree) return go.apply(b, arguments);
      b.add('');
      b.add('t:', Math.floor(Date.now() / 1000));
      b.requestState = '';
      if (!b.midTurn) {
        b.queue.insertChoice({ choice: 'beforeTurn' });
        b.queue.addChoice({ choice: 'residual' });
        b.midTurn = true;
      }
      b.hwHeld = true;
    };
  };
  const sharePool = (p, pool) => {
    const link = (key, get, set) => Object.defineProperty(p, key, { configurable: true, enumerable: true, get, set });
    link('hp', () => pool.hp, hp => {
      if (typeof hp === 'number' && !isNaN(hp)) pool.hp = clamp(Math.round(hp), pool.floor, pool.maxhp);
    });
    for (const key of ['maxhp', 'baseMaxhp']) link(key, () => pool.maxhp, () => {});
    link('boosts', () => pool.boosts, boosts => {
      if (p.battle.turn >= 1) for (const k of STATS) pool.boosts[k] = boosts[k] || 0;
    });
  };
  const faintAtZeroHp = b => {
    const fainting = b.sides.flatMap(side => side.active).filter(p => p?.hwWave && !p.fainted && !p.faintQueued && p.hp <= 0);
    for (const p of fainting) p.faint();
    if (fainting.length) b.faintMessages();
  };
  const faintBetweenActions = b => {
    if (b.hwWaveWrapped) return;
    b.hwWaveWrapped = true;
    const runAction = b.runAction;
    b.runAction = function () {
      // Not worth stopping the battle for, which is what attempt() would end up doing
      try { faintAtZeroHp(b); } catch (e) {}
      if (!b.ended) return runAction.apply(b, arguments);
    };
  };

  const makeSidesUneven = (b, wild, slots) => {
    if (b.gameType !== 'doubles') return;
    const trainer = b.sides[1 - wild.n];
    const nextTurn = b.nextTurn;
    trainer.active = trainer.active.slice(0, slots).map(() => null);
    trainer.slotConditions.length = slots;
    wild.active = wild.pokemon.map(() => null);
    b.hwWild = wild;
    b.nextTurn = function () {
      if (!b.hwFree || !wild.active.every(p => p.fainted)) return nextTurn.apply(b, arguments);
    };
    b.validTargetLoc = (loc, source, type) => {
      if (loc === 0) return true;
      const atFoe = loc > 0;
      const own = source.getLocOf(source);
      if (Math.abs(loc) > (atFoe ? source.side.foe : source.side).active.length) return false;
      if (loc === own) return type === 'adjacentAllyOrSelf';
      if (type === 'any') return true;
      if (type === 'adjacentFoe') return atFoe;
      if (!atFoe && Math.abs(loc - own) !== 1) return false;
      if (type === 'adjacentAlly' || type === 'adjacentAllyOrSelf') return !atFoe;
      return ['normal', 'randomNormal', 'scripted'].includes(type);
    };
  };
  const attach = b => {
    let count = 0;
    for (const p of b.sides.flatMap(side => side.pokemon)) {
      const { id, slots } = members.get(p.set.uuid) || {};
      const pool = pools.get(id);
      if (!pool) continue;
      count++;
      if (pool.unevenSides && !b.started) makeSidesUneven(b, p.side, slots);
      if (p.hwWave === id || p.hwBoss === id) continue;
      sharePool(p, pool);
      if (pool.wave) {
        p.hwWave = id;
        faintBetweenActions(b);
        continue;
      }
      p.hwOwnMoves = p.baseMoveSlots.map(slot => slot.id);
      fillMoveSlots(b, p, pool);
      p.hwBoss = b.hwPool = id;
      changeBattle(b, pool);
    }
    const pool = pools.get(b.hwPool);
    if (pool) b.sides.flatMap(side => side.pokemon).filter(p => !p.hwBoss && !p.hwWave).forEach(p => blockBanned(p, pool));
    return count;
  };

  const run = (b, action, { spread = false, isRepeat = false } = {}) => {
    const before = b.log.length;
    b.hwSpread = spread;
    attempt(b, () => b.runAction(action));
    b.hwSpread = false;
    // The first battle already showed the Z-Power line
    if (isRepeat) b.log = b.log.filter((line, i) => i < before || !line.startsWith('|-zpower|'));
    if (b.requestState || b.ended || b.hwError) b.hwHeld = false;
    const hasNews = b.log.slice(before).some(line => line && line !== '|' && line !== '|upkeep' && !line.startsWith('|t:|'));
    b.sendUpdates();
    return hasNews || !b.hwHeld;
  };
  const isBossMove = (a, id) => a.choice === 'move' && a.pokemon?.hwBoss === id;
  // The battle with the action that goes first in Showdown's order. If some are tied they all get the same chance, the
  // third one replaces the pick 1 in 3 times and so on
  const pickNext = list => {
    let best = null;
    let ties = 0;
    for (const each of list) {
      const b = each[1];
      const next = b.queue.peek();
      if (!b.hwHeld || b.ended || !next) continue;
      const order = best ? b.comparePriority(next, best[1].queue.peek()) : -1;
      if (order < 0) ties = 1;
      if (order < 0 || order === 0 && Math.random() * ++ties < 1) best = each;
    }
    return best;
  };
  const repeatElsewhere = (list, first, id, spread) => {
    let played = '';
    for (const [bid, b] of list) {
      const i = b.queue.list.findIndex(a => isBossMove(a, id));
      if (b === first || !b.hwHeld || b.ended || i < 0) continue;
      const [move] = b.queue.list.splice(i, 1);
      run(b, move, { spread, isRepeat: true });
      played += ',' + describe(bid, move);
    }
    return played;
  };
  const describe = (bid, a) => {
    const move = a.move ? ':' + a.move.id : '';
    const boss = a.pokemon?.hwBoss ? ':boss' : '';
    return bid + ':' + a.choice + move + boss;
  };
  const stopHittingEveryone = pool => { pool.hitsEveryone = pool.spread = false; };
  const clearTurn = (b, free) => {
    b.queue.clear();
    b.midTurn = b.hwHeld = false;
    b.hwFree = free;
    b.clearRequest();
    for (const p of b.hwWild.active) p.isActive = false;
  };
  const writeLine = BS.BattleStream.prototype._writeLine;
  BS.BattleStream.prototype._writeLine = function (type, message) {
    writeLine.call(this, type, message);
    if (type !== 'start') return;
    const b = this.battle;
    const start = b.start;
    b.start = function () {
      attempt(b, () => attach(b));
      return start.apply(b, arguments);
    };
  };
  return {
    attach: battleId => String(battleMap.has(battleId) ? attach(battleOf(battleId)) : -1),
    setHp(id, hp, maxhp) {
      if (!pools.has(id)) {
        pools.set(id, { floor: 1, moves: [], banned: new Set(), boosts: Object.fromEntries(STATS.map(k => [k, 0])) });
      }
      const pool = pools.get(id);
      pool.maxhp = maxhp;
      pool.hp = clamp(hp, pool.floor, maxhp);
    },
    read(id) {
      const pool = pools.get(id);
      return pool && pool.hp + '/' + pool.maxhp + '/' + stagesOf(pool);
    },
    setMoves(id, moves) {
      pools.get(id).moves = moves.split(',').filter(Boolean);
      updateMoves(id);
    },
    banMoves(id, moves) { pools.get(id).banned = new Set(moves.split(',').filter(Boolean).map(Dex.toID)); },
    getTarget: moveId => Dex.moves.get(moveId).target,
    setExtraMove(id, move) {
      pools.get(id).extraMove = move;
      updateMoves(id);
    },
    boost(id, changes) {
      const { boosts } = pools.get(id);
      for (const [stat, by] of changes.split(',').map(change => change.split(':'))) {
        if (stat in boosts) boosts[stat] = clamp(boosts[stat] + Number(by), -6, 6);
      }
    },
    resetBoosts(id) {
      const { boosts } = pools.get(id);
      for (const stat of STATS) boosts[stat] = 0;
    },
    status: id => battles(id).map(([bid, b]) => bid + '=' + stateOf(b) + '=' + b.turn + (b.hwError ? '=error' : '')).join(';'),
    takeError(battleId) {
      const b = battleOf(battleId);
      const error = b?.hwError;
      if (b) b.hwError = '';
      return error;
    },
    step(id) {
      const pool = pools.get(id);
      const list = battles(id).filter(([, b]) => stateOf(b) === 'held');
      let played = '';
      // Keeps going past actions that don't show anything
      for (let guard = 0; guard < 64; guard++) {
        const next = pickNext(list);
        if (!next) return played;
        const [bid, b] = next;
        const action = b.queue.shift();
        const hitsEveryone = pool.hitsEveryone && isBossMove(action, id);
        const hasNews = run(b, action, { spread: hitsEveryone && pool.spread });
        played = describe(bid, action);
        if (hitsEveryone) {
          played += repeatElsewhere(list, b, id, pool.spread);
          stopHittingEveryone(pool);
        }
        if (hasNews || hitsEveryone) return played;
      }
      return played;
    },
    finish(id) {
      const done = battles(id).map(([, b]) => b).filter(b => stateOf(b) === 'done');
      for (const b of done) {
        b.hwHeld = false;
        attempt(b, () => b.nextTurn());
        b.midTurn = false;
        b.queue.clear();
        b.sendUpdates();
      }
      stopHittingEveryone(pools.get(id));
      return String(done.length);
    },
    cancel(id, all) {
      const acts = ['move', 'beforeTurnMove', 'priorityChargeMove'];
      if (all) acts.push('switch', 'shift', 'megaEvo', 'megaEvoX', 'megaEvoY', 'runDynamax', 'terastallize', 'event');
      let count = 0;
      for (const [, b] of battles(id)) {
        const keep = b.queue.list.filter(a => !a.pokemon || !all && a.pokemon.hwBoss !== id || !acts.includes(a.choice));
        count += b.queue.list.length - keep.length;
        b.queue.list = keep;
      }
      stopHittingEveryone(pools.get(id));
      return String(count);
    },
    hitEveryone(id, spread) { Object.assign(pools.get(id), { hitsEveryone: true, spread }); },
    transform(id, form, level, ability, item, zItem, moves) {
      const pool = pools.get(id);
      if (moves) pool.moves = moves.split(',');
      let out = '';
      for (const [, b] of battles(id)) {
        const p = bossOf(b);
        const species = form ? b.dex.species.get(form) : p.species;
        if (level) p.level = p.set.level = level;
        if (species.exists && p.setSpecies(species, null)) {
          p.baseSpecies = species;
          const shownLevel = p.level === 100 ? '' : 'L' + p.level;
          p.details = [species.name, p.uuid, shownLevel, p.gender, p.set.shiny ? 'shiny' : '']
            .filter(Boolean).join(', ');
        }
        if (ability) {
          p.setAbility(ability, null, true);
          p.baseAbility = p.ability;
        }
        if (item) {
          p.item = Dex.toID(item);
          p.itemState = { id: p.item, target: p };
        }
        if (zItem) pool.zItem = Dex.toID(zItem);
        fillMoveSlots(b, p, pool);
        // Moves go by slot. If it hasn't moved yet it needs the new list
        if (b.requestState === 'move') p.side.emitRequest(b.getRequests('move')[p.side.n]);
        out = [p.species.name, p.ability, p.item, 'L' + p.level, p.moveSlots.map(m => m.id)].join('/');
      }
      return out;
    },
    score(battleId, moveId) {
      const b = battleOf(battleId);
      const boss = b && bossOf(b);
      const move = b?.dex.getActiveMove(moveId);
      const foe = b?.sides.flatMap(side => side.active).find(p => p && !p.hwBoss && !p.fainted && p.hp > 0);
      if (!boss || !foe || !move.exists || move.category === 'Status') return '0';
      let damage = 0;
      // Some moves can't be worked out like this and then they score 0
      try { damage = Number(b.actions.getDamage(boss, foe, move, true)) || 0; } catch (e) {}
      return String(Math.min(damage / foe.hp, 1) + (damage >= foe.hp ? 1 : 0));
    },
    callIn(battleId, packed) {
      const b = battleOf(battleId);
      const wild = b?.hwWild;
      if (!wild || b.ended) return 'none';
      const Pokemon = wild.active[0].constructor;
      if (!b.hwFree) b.hwAway = bossOf(b);
      clearTurn(b, true);
      const team = b.getTeam({ team: packed }).map(set => new Pokemon(set, wild));
      wild.pokemon = team;
      wild.active = team.slice();
      wild.pokemonLeft = team.length + 1;
      while (wild.slotConditions.length < team.length) wild.slotConditions.push({});
      team.forEach((p, position) => Object.assign(p, { position, isActive: true }));
      attempt(b, () => {
        attach(b);
        for (const p of team) b.actions.runSwitch(p);
        b.nextTurn();
      });
      b.sendUpdates();
      return b.sides.map(side => side.active.length).join('v');
    },
    faintWave(battleId) {
      const b = battleOf(battleId);
      if (!b || b.ended) return;
      attempt(b, () => faintAtZeroHp(b));
      b.sendUpdates();
    },
    isSwitching(battleId) {
      const b = battleOf(battleId);
      return String(b?.requestState === 'switch' && !b.ended);
    },
    runSwitches(battleId) {
      const b = battleOf(battleId);
      if (!b?.hwHeld || b.ended) return 'false';
      const own = a => a.pokemon && !a.pokemon.hwBoss && !a.pokemon.hwWave && ['instaswitch', 'runSwitch'].includes(a.choice);
      const next = () => b.queue.list.findIndex(own);
      let count = 0;
      for (let i = next(); i >= 0 && count < 16; i = next(), count++) run(b, b.queue.list.splice(i, 1)[0]);
      return String(count > 0);
    },
    sendBack(battleId) {
      const b = battleOf(battleId);
      const boss = b?.hwAway;
      if (!boss || b.ended) return;
      const wild = b.hwWild;
      clearTurn(b, false);
      Object.assign(wild, { pokemon: [boss], active: [boss], pokemonLeft: 1 });
      Object.assign(boss, { position: 0, isActive: true, isStarted: true, activeTurns: 0 });
      b.hwAway = null;
      for (const p of b.sides[1 - wild.n].pokemon) {
        if (p.lastMoveTargetLoc > 1) p.lastMoveTargetLoc = 1;
      }
    },
    startNextTurn(battleId) {
      const b = battleOf(battleId);
      if (!b || b.ended || b.midTurn || b.requestState) return;
      attempt(b, () => b.nextTurn());
      b.sendUpdates();
    },
    addMember(uuid, id, slots) { members.set(uuid, { id, slots }); },
    markAsWave(id) { Object.assign(pools.get(id), { wave: true, floor: 0 }); },
    unevenSides(id) { pools.get(id).unevenSides = true; },
    removeMember(uuid) { members.delete(uuid); },
    dropPool(id) {
      pools.delete(id);
      for (const [uuid, member] of members) {
        if (member.id === id) members.delete(uuid);
      }
    }
  };
})()
