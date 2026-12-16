window.qsaAutoLogin = function (username, password, submit) {
  if (window.__qsaLoginRunning) return;
  window.__qsaLoginRunning = true;
  var attempts = 0;

  function visible(el) {
    return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
  }

  function setValue(el, value) {
    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
    el.focus();
    setter.call(el, value);
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
  }

  function run() {
    var passwordField = Array.prototype.find.call(document.querySelectorAll('input[type="password"]'), visible);
    if (!passwordField) {
      if (++attempts < 30) setTimeout(run, 300);
      else window.__qsaLoginRunning = false;
      return;
    }
    var scope = passwordField.form || document;
    var candidates = Array.prototype.filter.call(scope.querySelectorAll('input'), function (el) {
      var type = (el.getAttribute('type') || 'text').toLowerCase();
      return visible(el) && (type === 'text' || type === 'email') &&
        (el.compareDocumentPosition(passwordField) & Node.DOCUMENT_POSITION_FOLLOWING);
    });
    var userField = candidates[candidates.length - 1];
    if (userField && username) setValue(userField, username);
    setValue(passwordField, password);
    window.__qsaLoginRunning = false;
    if (!submit) return;
    setTimeout(function () {
      var button = scope.querySelector('button[type="submit"], input[type="submit"]') ||
        Array.prototype.find.call(scope.querySelectorAll('button'), visible);
      if (button) {
        button.click();
      } else if (passwordField.form) {
        if (passwordField.form.requestSubmit) passwordField.form.requestSubmit();
        else passwordField.form.submit();
      }
    }, 150);
  }

  run();
};
