/*
 * Desk AI Buddy: voice bridge.
 * Android's WebView does not include the browser speech API that Chrome has,
 * so this file recreates window.SpeechRecognition / webkitSpeechRecognition and
 * hands the work to the phone's own speech recognizer through window.DABSpeech.
 */
(function () {
  if (window.__dabSpeechInstalled) return;
  window.__dabSpeechInstalled = true;

  var active = null;

  function bridge() { return window.DABSpeech || null; }

  function makeResult(texts, confs, isFinal) {
    var alts = [];
    for (var i = 0; i < texts.length; i++) {
      alts.push({
        transcript: texts[i],
        confidence: (confs && confs[i] > 0) ? confs[i] : 0.9
      });
    }
    alts.isFinal = !!isFinal;
    alts.item = function (n) { return alts[n]; };
    return alts;
  }

  function Recognition() {
    this.lang = 'en-US';
    this.continuous = false;
    this.interimResults = false;
    this.maxAlternatives = 1;
    this.grammars = null;
    this.onaudiostart = null;
    this.onsoundstart = null;
    this.onspeechstart = null;
    this.onspeechend = null;
    this.onsoundend = null;
    this.onaudioend = null;
    this.onresult = null;
    this.onnomatch = null;
    this.onerror = null;
    this.onstart = null;
    this.onend = null;
    this._listeners = {};
  }

  Recognition.prototype.addEventListener = function (type, fn) {
    (this._listeners[type] = this._listeners[type] || []).push(fn);
  };

  Recognition.prototype.removeEventListener = function (type, fn) {
    var list = this._listeners[type] || [];
    var i = list.indexOf(fn);
    if (i > -1) list.splice(i, 1);
  };

  Recognition.prototype._emit = function (type, extra) {
    var ev = extra || {};
    ev.type = type;
    ev.target = this;
    var self = this;
    var handler = this['on' + type];
    if (typeof handler === 'function') {
      try { handler.call(this, ev); } catch (e) { console.error(e); }
    }
    (this._listeners[type] || []).slice().forEach(function (fn) {
      try { fn.call(self, ev); } catch (e) { console.error(e); }
    });
  };

  Recognition.prototype._finish = function () {
    this._emit('audioend');
    this._emit('end');
    if (active === this) active = null;
  };

  Recognition.prototype.start = function () {
    var b = bridge();
    if (active) {
      // Drop any earlier session quietly; the page just asked for a new one.
      active = null;
      if (b) b.abort();
    }
    active = this;
    if (!b) {
      var self = this;
      setTimeout(function () {
        if (active === self) {
          self._emit('error', { error: 'service-not-allowed', message: 'No speech bridge' });
          self._finish();
        }
      }, 0);
      return;
    }
    b.start(String(this.lang || 'en-US'), !!this.interimResults);
  };

  Recognition.prototype.stop = function () {
    if (active !== this) return;
    var b = bridge();
    if (b) b.stop();
  };

  Recognition.prototype.abort = function () {
    if (active !== this) return;
    var b = bridge();
    if (b) b.abort();
    this._emit('error', { error: 'aborted', message: 'aborted' });
    this._finish();
  };

  // Called by the app (Java) with events from the phone's recognizer.
  window.__dabSpeechEvent = function (e) {
    var r = active;
    if (!r || !e) return;
    switch (e.type) {
      case 'start':
        r._emit('start');
        r._emit('audiostart');
        break;
      case 'speechstart':
        r._emit('soundstart');
        r._emit('speechstart');
        break;
      case 'speechend':
        r._emit('speechend');
        r._emit('soundend');
        break;
      case 'result':
        var res = makeResult(e.texts || [], e.confs || [], e.final);
        var list = [res];
        list.item = function (n) { return list[n]; };
        r._emit('result', { resultIndex: 0, results: list });
        break;
      case 'error':
        r._emit('error', { error: e.error || 'unknown', message: e.error || '' });
        break;
      case 'end':
        r._finish();
        break;
    }
  };

  window.SpeechRecognition = Recognition;
  window.webkitSpeechRecognition = Recognition;
})();
