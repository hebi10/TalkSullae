"use strict";

const message = document.getElementById("message");
const invite = document.getElementById("invite");
const input = document.getElementById("code");
const copy = document.getElementById("copy");
const open = document.getElementById("open");
let currentCode = "";

function displayInvitation() {
  const fragment = window.location.hash;
  const match = /^#code=([A-Za-z0-9]{20}\.[A-Za-z0-9_-]{43})$/.exec(fragment);
  currentCode = match && window.location.search === "" ? match[1] : "";
  invite.hidden = !currentCode;
  input.value = currentCode;

  if (currentCode) {
    open.href = "talksullae://invite?code=" + currentCode;
    message.textContent = "톡술래에서 초대를 확인하세요.";
  } else {
    open.removeAttribute("href");
    message.textContent = "초대 링크가 올바르지 않습니다. 친구에게 새 링크를 요청해 주세요.";
  }
}

copy.addEventListener("click", async () => {
  const code = currentCode;
  if (!code) return;

  try {
    await navigator.clipboard.writeText(code);
    if (code === currentCode) {
      message.textContent = "초대 코드를 복사했습니다. 앱에서 초대 코드를 붙여 넣으세요.";
    }
  } catch {
    if (code === currentCode) {
      input.focus();
      input.select();
      message.textContent = "선택한 초대 코드를 직접 복사해 주세요.";
    }
  }
});

window.addEventListener("hashchange", displayInvitation);
displayInvitation();
