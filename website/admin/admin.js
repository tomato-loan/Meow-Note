/* 喵记后台：哈希路由与原生 DOM。所有文字都经 textContent 写入，不拼接 HTML。 */
(() => {
  "use strict";

  if (window.top !== window.self) {
    document.body.textContent = "后台不能在框架中打开。";
    return;
  }

  const API = "/api/admin";
  const app = document.getElementById("app");
  const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
  const compact = matchMedia("(max-width: 839px)");

  // ================= 基础工具 =================

  // 图标取自 Google Material Symbols Rounded（Apache 2.0），侧栏当前页换用同名填充版
  const ICONS = {
    overview: "M520-640v-160q0-17 11.5-28.5T560-840h240q17 0 28.5 11.5T840-800v160q0 17-11.5 28.5T800-600H560q-17 0-28.5-11.5T520-640ZM120-480v-320q0-17 11.5-28.5T160-840h240q17 0 28.5 11.5T440-800v320q0 17-11.5 28.5T400-440H160q-17 0-28.5-11.5T120-480Zm400 320v-320q0-17 11.5-28.5T560-520h240q17 0 28.5 11.5T840-480v320q0 17-11.5 28.5T800-120H560q-17 0-28.5-11.5T520-160Zm-400 0v-160q0-17 11.5-28.5T160-360h240q17 0 28.5 11.5T440-320v160q0 17-11.5 28.5T400-120H160q-17 0-28.5-11.5T120-160Zm80-360h160v-240H200v240Zm400 320h160v-240H600v240Zm0-480h160v-80H600v80ZM200-200h160v-80H200v80Zm160-320Zm240-160Zm0 240ZM360-280Z",
    users: "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm800 112H738q11-18 16.5-38.5T760-240v-40q0-44-24.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160ZM360-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 47t47 113ZM120-240h480v-32q0-11-5.5-20T580-306q-54-27-109-40.5T360-360q-56 0-111 13.5T140-306q-9 5-14.5 14t-5.5 20v32Zm240-320q33 0 56.5-23.5T440-640q0-33-23.5-56.5T360-720q-33 0-56.5 23.5T280-640q0 33 23.5 56.5T360-560Zm0 320Zm0-400Z",
    report: "M280-400v240q0 17-11.5 28.5T240-120q-17 0-28.5-11.5T200-160v-600q0-17 11.5-28.5T240-800h287q14 0 25 9t14 23l10 48h184q17 0 28.5 11.5T800-680v320q0 17-11.5 28.5T760-320H553q-14 0-25-9t-14-23l-10-48H280Zm306 0h134v-240H543q-14 0-25-9t-14-23l-10-48H280v240h257q14 0 25 9t14 23l10 48Zm-86-160Z",
    share: "M280-280q-83 0-141.5-58.5T80-480q0-83 58.5-141.5T280-680h120q17 0 28.5 11.5T440-640q0 17-11.5 28.5T400-600H280q-50 0-85 35t-35 85q0 50 35 85t85 35h120q17 0 28.5 11.5T440-320q0 17-11.5 28.5T400-280H280Zm80-160q-17 0-28.5-11.5T320-480q0-17 11.5-28.5T360-520h240q17 0 28.5 11.5T640-480q0 17-11.5 28.5T600-440H360Zm200 160q-17 0-28.5-11.5T520-320q0-17 11.5-28.5T560-360h120q50 0 85-35t35-85q0-50-35-85t-85-35H560q-17 0-28.5-11.5T520-640q0-17 11.5-28.5T560-680h120q83 0 141.5 58.5T880-480q0 83-58.5 141.5T680-280H560Z",
    cloud: "M260-160q-91 0-155.5-63T40-377q0-78 47-139t123-78q25-92 100-149t170-57q117 0 198.5 81.5T760-520q69 8 114.5 59.5T920-340q0 75-52.5 127.5T740-160H260Zm0-80h480q42 0 71-29t29-71q0-42-29-71t-71-29h-60v-80q0-83-58.5-141.5T480-720q-83 0-141.5 58.5T280-520h-20q-58 0-99 41t-41 99q0 58 41 99t99 41Zm220-240Z",
    log: "M480-120q-126 0-223-76.5T131-392q-4-15 6-27.5t27-14.5q16-2 29 6t18 24q24 90 99 147t170 57q117 0 198.5-81.5T760-480q0-117-81.5-198.5T480-760q-69 0-129 32t-101 88h70q17 0 28.5 11.5T360-600q0 17-11.5 28.5T320-560H160q-17 0-28.5-11.5T120-600v-160q0-17 11.5-28.5T160-800q17 0 28.5 11.5T200-760v54q51-64 124.5-99T480-840q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-480q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-120Zm40-376 100 100q11 11 11 28t-11 28q-11 11-28 11t-28-11L452-452q-6-6-9-13.5t-3-15.5v-159q0-17 11.5-28.5T480-680q17 0 28.5 11.5T520-640v144Z",
    settings: "M433-80q-27 0-46.5-18T363-142l-9-66q-13-5-24.5-12T307-235l-62 26q-25 11-50 2t-39-32l-47-82q-14-23-8-49t27-43l53-40q-1-7-1-13.5v-27q0-6.5 1-13.5l-53-40q-21-17-27-43t8-49l47-82q14-23 39-32t50 2l62 26q11-8 23-15t24-12l9-66q4-26 23.5-44t46.5-18h94q27 0 46.5 18t23.5 44l9 66q13 5 24.5 12t22.5 15l62-26q25-11 50-2t39 32l47 82q14 23 8 49t-27 43l-53 40q1 7 1 13.5v27q0 6.5-2 13.5l53 40q21 17 27 43t-8 49l-48 82q-14 23-39 32t-50-2l-60-26q-11 8-23 15t-24 12l-9 66q-4 26-23.5 44T527-80h-94Zm7-80h79l14-106q31-8 57.5-23.5T639-327l99 41 39-68-86-65q5-14 7-29.5t2-31.5q0-16-2-31.5t-7-29.5l86-65-39-68-99 42q-22-23-48.5-38.5T533-694l-13-106h-79l-14 106q-31 8-57.5 23.5T321-633l-99-41-39 68 86 64q-5 15-7 30t-2 32q0 16 2 31t7 30l-86 65 39 68 99-42q22 23 48.5 38.5T427-266l13 106Zm42-180q58 0 99-41t41-99q0-58-41-99t-99-41q-59 0-99.5 41T342-480q0 58 40.5 99t99.5 41Zm-2-140Z",
    logout: "M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h240q17 0 28.5 11.5T480-800q0 17-11.5 28.5T440-760H200v560h240q17 0 28.5 11.5T480-160q0 17-11.5 28.5T440-120H200Zm487-320H400q-17 0-28.5-11.5T360-480q0-17 11.5-28.5T400-520h287l-75-75q-11-11-11-27t11-28q11-12 28-12.5t29 11.5l143 143q12 12 12 28t-12 28L669-309q-12 12-28.5 11.5T612-310q-11-12-10.5-28.5T613-366l74-74Z",
    search: "M380-320q-109 0-184.5-75.5T120-580q0-109 75.5-184.5T380-840q109 0 184.5 75.5T640-580q0 44-14 83t-38 69l224 224q11 11 11 28t-11 28q-11 11-28 11t-28-11L532-372q-30 24-69 38t-83 14Zm0-80q75 0 127.5-52.5T560-580q0-75-52.5-127.5T380-760q-75 0-127.5 52.5T200-580q0 75 52.5 127.5T380-400Z",
    back: "m313-440 196 196q12 12 11.5 28T508-188q-12 11-28 11.5T452-188L188-452q-6-6-8.5-13t-2.5-15q0-8 2.5-15t8.5-13l264-264q11-11 27.5-11t28.5 11q12 12 12 28.5T508-715L313-520h447q17 0 28.5 11.5T800-480q0 17-11.5 28.5T760-440H313Z",
    close: "M480-424 284-228q-11 11-28 11t-28-11q-11-11-11-28t11-28l196-196-196-196q-11-11-11-28t11-28q11-11 28-11t28 11l196 196 196-196q11-11 28-11t28 11q11 11 11 28t-11 28L536-480l196 196q11 11 11 28t-11 28q-11 11-28 11t-28-11L480-424Z",
    check: "m382-354 339-339q12-12 28-12t28 12q12 12 12 28.5T777-636L410-268q-12 12-28 12t-28-12L182-440q-12-12-11.5-28.5T183-497q12-12 28.5-12t28.5 12l142 143Z",
    down: "M480-361q-8 0-15-2.5t-13-8.5L268-556q-11-11-11-28t11-28q11-11 28-11t28 11l156 156 156-156q11-11 28-11t28 11q11 11 11 28t-11 28L508-372q-6 6-13 8.5t-15 2.5Z",
    open: "M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h240q17 0 28.5 11.5T480-800q0 17-11.5 28.5T440-760H200v560h560v-240q0-17 11.5-28.5T800-480q17 0 28.5 11.5T840-440v240q0 33-23.5 56.5T760-120H200Zm560-584L416-360q-11 11-28 11t-28-11q-11-11-11-28t11-28l344-344H600q-17 0-28.5-11.5T560-800q0-17 11.5-28.5T600-840h200q17 0 28.5 11.5T840-800v200q0 17-11.5 28.5T800-560q-17 0-28.5-11.5T760-600v-104Z",
    lock: "M240-80q-33 0-56.5-23.5T160-160v-400q0-33 23.5-56.5T240-640h40v-80q0-83 58.5-141.5T480-920q83 0 141.5 58.5T680-720v80h40q33 0 56.5 23.5T800-560v400q0 33-23.5 56.5T720-80H240Zm0-80h480v-400H240v400Zm240-120q33 0 56.5-23.5T560-360q0-33-23.5-56.5T480-440q-33 0-56.5 23.5T400-360q0 33 23.5 56.5T480-280ZM360-640h240v-80q0-50-35-85t-85-35q-50 0-85 35t-35 85v80ZM240-160v-400 400Z",
    refresh: "M480-160q-134 0-227-93t-93-227q0-134 93-227t227-93q69 0 132 28.5T720-690v-70q0-17 11.5-28.5T760-800q17 0 28.5 11.5T800-760v200q0 17-11.5 28.5T760-520H560q-17 0-28.5-11.5T520-560q0-17 11.5-28.5T560-600h128q-32-56-87.5-88T480-720q-100 0-170 70t-70 170q0 100 70 170t170 70q68 0 124.5-34.5T692-367q8-14 22.5-19.5t29.5-.5q16 5 23 21t-1 30q-41 80-117 128t-169 48Z",
    edit: "M200-200h57l391-391-57-57-391 391v57Zm-40 80q-17 0-28.5-11.5T120-160v-97q0-16 6-30.5t17-25.5l505-504q12-11 26.5-17t30.5-6q16 0 31 6t26 18l55 56q12 11 17.5 26t5.5 30q0 16-5.5 30.5T817-647L313-143q-11 11-25.5 17t-30.5 6h-97Zm600-584-56-56 56 56Zm-141 85-28-29 57 57-29-28Z",
    image: "M200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h560q33 0 56.5 23.5T840-760v560q0 33-23.5 56.5T760-120H200Zm0-80h560v-560H200v560Zm0 0v-560 560Zm80-80h400q12 0 18-11t-2-21L586-459q-6-8-16-8t-16 8L450-320l-74-99q-6-8-16-8t-16 8l-80 107q-8 10-2 21t18 11Z",
    devices: "M140-160q-25 0-42.5-17.5T80-220q0-25 17.5-42.5T140-280h20v-440q0-33 23.5-56.5T240-800h560q17 0 28.5 11.5T840-760q0 17-11.5 28.5T800-720H240v440h180q25 0 42.5 17.5T480-220q0 25-17.5 42.5T420-160H140Zm460 0q-17 0-28.5-11.5T560-200v-400q0-17 11.5-28.5T600-640h240q17 0 28.5 11.5T880-600v400q0 17-11.5 28.5T840-160H600Zm40-120h160v-280H640v280Zm0 0h160-160Z",
    block: "M480-80q-83 0-156-31.5T197-197q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80q54 0 104-17.5t92-50.5L228-676q-33 42-50.5 92T160-480q0 134 93 227t227 93Zm252-124q33-42 50.5-92T800-480q0-134-93-227t-227-93q-54 0-104 17.5T284-732l448 448Z",
    trash: "M280-120q-33 0-56.5-23.5T200-200v-520q-17 0-28.5-11.5T160-760q0-17 11.5-28.5T200-800h160q0-17 11.5-28.5T400-840h160q17 0 28.5 11.5T600-800h160q17 0 28.5 11.5T800-760q0 17-11.5 28.5T760-720v520q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520ZM400-280q17 0 28.5-11.5T440-320v-280q0-17-11.5-28.5T400-640q-17 0-28.5 11.5T360-600v280q0 17 11.5 28.5T400-280Zm160 0q17 0 28.5-11.5T600-320v-280q0-17-11.5-28.5T560-640q-17 0-28.5 11.5T520-600v280q0 17 11.5 28.5T560-280ZM280-720v520-520Z",
    restore: "M280-120q-33 0-56.5-23.5T200-200v-520q-17 0-28.5-11.5T160-760q0-17 11.5-28.5T200-800h160q0-17 11.5-28.5T400-840h160q17 0 28.5 11.5T600-800h160q17 0 28.5 11.5T800-760q0 17-11.5 28.5T760-720v520q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520Zm-400 0v520-520Zm160 234v126q0 17 11.5 28.5T480-320q17 0 28.5-11.5T520-360v-126l36 35q11 11 27.5 11t28.5-12q11-11 11-28t-11-28L508-612q-12-12-28-12t-28 12L348-508q-11 11-11.5 27.5T348-452q11 11 27.5 11.5T404-451l36-35Z",
    more: "M480-160q-33 0-56.5-23.5T400-240q0-33 23.5-56.5T480-320q33 0 56.5 23.5T560-240q0 33-23.5 56.5T480-160Zm0-240q-33 0-56.5-23.5T400-480q0-33 23.5-56.5T480-560q33 0 56.5 23.5T560-480q0 33-23.5 56.5T480-400Zm0-240q-33 0-56.5-23.5T400-720q0-33 23.5-56.5T480-800q33 0 56.5 23.5T560-720q0 33-23.5 56.5T480-640Z",
    note: "M360-240h240q17 0 28.5-11.5T640-280q0-17-11.5-28.5T600-320H360q-17 0-28.5 11.5T320-280q0 17 11.5 28.5T360-240Zm0-160h240q17 0 28.5-11.5T640-440q0-17-11.5-28.5T600-480H360q-17 0-28.5 11.5T320-440q0 17 11.5 28.5T360-400ZM240-80q-33 0-56.5-23.5T160-160v-640q0-33 23.5-56.5T240-880h287q16 0 30.5 6t25.5 17l194 194q11 11 17 25.5t6 30.5v447q0 33-23.5 56.5T720-80H240Zm280-560v-160H240v640h480v-440H560q-17 0-28.5-11.5T520-640ZM240-800v200-200 640-640Z",
    folder: "M160-160q-33 0-56.5-23.5T80-240v-480q0-33 23.5-56.5T160-800h207q16 0 30.5 6t25.5 17l57 57h320q33 0 56.5 23.5T880-640v400q0 33-23.5 56.5T800-160H160Zm0-80h640v-400H447l-80-80H160v480Zm0 0v-480 480Z",
    todo: "m424-424-86-86q-11-11-28-11t-28 11q-11 11-11 28t11 28l114 114q12 12 28 12t28-12l226-226q11-11 11-28t-11-28q-11-11-28-11t-28 11L424-424ZM200-120q-33 0-56.5-23.5T120-200v-560q0-33 23.5-56.5T200-840h560q33 0 56.5 23.5T840-760v560q0 33-23.5 56.5T760-120H200Zm0-80h560v-560H200v560Zm0-560v560-560Z",
    selectAll: "M160-760q-17 0-28.5-11.5T120-800q0-17 11.5-28.5T160-840q17 0 28.5 11.5T200-800q0 17-11.5 28.5T160-760Zm160 0q-17 0-28.5-11.5T280-800q0-17 11.5-28.5T320-840q17 0 28.5 11.5T360-800q0 17-11.5 28.5T320-760Zm160 0q-17 0-28.5-11.5T440-800q0-17 11.5-28.5T480-840q17 0 28.5 11.5T520-800q0 17-11.5 28.5T480-760Zm160 0q-17 0-28.5-11.5T600-800q0-17 11.5-28.5T640-840q17 0 28.5 11.5T680-800q0 17-11.5 28.5T640-760Zm160 0q-17 0-28.5-11.5T760-800q0-17 11.5-28.5T800-840q17 0 28.5 11.5T840-800q0 17-11.5 28.5T800-760ZM160-600q-17 0-28.5-11.5T120-640q0-17 11.5-28.5T160-680q17 0 28.5 11.5T200-640q0 17-11.5 28.5T160-600Zm640 0q-17 0-28.5-11.5T760-640q0-17 11.5-28.5T800-680q17 0 28.5 11.5T840-640q0 17-11.5 28.5T800-600ZM160-440q-17 0-28.5-11.5T120-480q0-17 11.5-28.5T160-520q17 0 28.5 11.5T200-480q0 17-11.5 28.5T160-440Zm640 0q-17 0-28.5-11.5T760-480q0-17 11.5-28.5T800-520q17 0 28.5 11.5T840-480q0 17-11.5 28.5T800-440ZM160-280q-17 0-28.5-11.5T120-320q0-17 11.5-28.5T160-360q17 0 28.5 11.5T200-320q0 17-11.5 28.5T160-280Zm640 0q-17 0-28.5-11.5T760-320q0-17 11.5-28.5T800-360q17 0 28.5 11.5T840-320q0 17-11.5 28.5T800-280ZM160-120q-17 0-28.5-11.5T120-160q0-17 11.5-28.5T160-200q17 0 28.5 11.5T200-160q0 17-11.5 28.5T160-120Zm160 0q-17 0-28.5-11.5T280-160q0-17 11.5-28.5T320-200q17 0 28.5 11.5T360-160q0 17-11.5 28.5T320-120Zm160 0q-17 0-28.5-11.5T440-160q0-17 11.5-28.5T480-200q17 0 28.5 11.5T520-160q0 17-11.5 28.5T480-120Zm160 0q-17 0-28.5-11.5T600-160q0-17 11.5-28.5T640-200q17 0 28.5 11.5T680-160q0 17-11.5 28.5T640-120Zm160 0q-17 0-28.5-11.5T760-160q0-17 11.5-28.5T800-200q17 0 28.5 11.5T840-160q0 17-11.5 28.5T800-120ZM360-280q-33 0-56.5-23.5T280-360v-240q0-33 23.5-56.5T360-680h240q33 0 56.5 23.5T680-600v240q0 33-23.5 56.5T600-280H360Zm0-80h240v-240H360v240Z",
  };
  const ICONS_FILL = {
    overview: "M560-600q-17 0-28.5-11.5T520-640v-160q0-17 11.5-28.5T560-840h240q17 0 28.5 11.5T840-800v160q0 17-11.5 28.5T800-600H560ZM160-440q-17 0-28.5-11.5T120-480v-320q0-17 11.5-28.5T160-840h240q17 0 28.5 11.5T440-800v320q0 17-11.5 28.5T400-440H160Zm400 320q-17 0-28.5-11.5T520-160v-320q0-17 11.5-28.5T560-520h240q17 0 28.5 11.5T840-480v320q0 17-11.5 28.5T800-120H560Zm-400 0q-17 0-28.5-11.5T120-160v-160q0-17 11.5-28.5T160-360h240q17 0 28.5 11.5T440-320v160q0 17-11.5 28.5T400-120H160Z",
    users: "M40-272q0-34 17.5-62.5T104-378q62-31 126-46.5T360-440q66 0 130 15.5T616-378q29 15 46.5 43.5T680-272v32q0 33-23.5 56.5T600-160H120q-33 0-56.5-23.5T40-240v-32Zm698 112q11-18 16.5-38.5T760-240v-40q0-44-24.5-84.5T666-434q51 6 96 20.5t84 35.5q36 20 55 44.5t19 53.5v40q0 33-23.5 56.5T840-160H738ZM360-480q-66 0-113-47t-47-113q0-66 47-113t113-47q66 0 113 47t47 113q0 66-47 113t-113 47Zm400-160q0 66-47 113t-113 47q-11 0-28-2.5t-28-5.5q27-32 41.5-71t14.5-81q0-42-14.5-81T544-792q14-5 28-6.5t28-1.5q66 0 113 47t47 113Z",
    report: "M280-400v240q0 17-11.5 28.5T240-120q-17 0-28.5-11.5T200-160v-600q0-17 11.5-28.5T240-800h287q14 0 25 9t14 23l10 48h184q17 0 28.5 11.5T800-680v320q0 17-11.5 28.5T760-320H553q-14 0-25-9t-14-23l-10-48H280Z",
    share: "M280-280q-83 0-141.5-58.5T80-480q0-83 58.5-141.5T280-680h120q17 0 28.5 11.5T440-640q0 17-11.5 28.5T400-600H280q-50 0-85 35t-35 85q0 50 35 85t85 35h120q17 0 28.5 11.5T440-320q0 17-11.5 28.5T400-280H280Zm80-160q-17 0-28.5-11.5T320-480q0-17 11.5-28.5T360-520h240q17 0 28.5 11.5T640-480q0 17-11.5 28.5T600-440H360Zm200 160q-17 0-28.5-11.5T520-320q0-17 11.5-28.5T560-360h120q50 0 85-35t35-85q0-50-35-85t-85-35H560q-17 0-28.5-11.5T520-640q0-17 11.5-28.5T560-680h120q83 0 141.5 58.5T880-480q0 83-58.5 141.5T680-280H560Z",
    cloud: "M260-160q-91 0-155.5-63T40-377q0-78 47-139t123-78q25-92 100-149t170-57q117 0 198.5 81.5T760-520q69 8 114.5 59.5T920-340q0 75-52.5 127.5T740-160H260Z",
    log: "M480-120q-126 0-223-76.5T131-392q-4-15 6-27.5t27-14.5q16-2 29 6t18 24q24 90 99 147t170 57q117 0 198.5-81.5T760-480q0-117-81.5-198.5T480-760q-69 0-129 32t-101 88h70q17 0 28.5 11.5T360-600q0 17-11.5 28.5T320-560H160q-17 0-28.5-11.5T120-600v-160q0-17 11.5-28.5T160-800q17 0 28.5 11.5T200-760v54q51-64 124.5-99T480-840q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-480q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-120Zm40-376 100 100q11 11 11 28t-11 28q-11 11-28 11t-28-11L452-452q-6-6-9-13.5t-3-15.5v-159q0-17 11.5-28.5T480-680q17 0 28.5 11.5T520-640v144Z",
    settings: "M433-80q-27 0-46.5-18T363-142l-9-66q-13-5-24.5-12T307-235l-62 26q-25 11-50 2t-39-32l-47-82q-14-23-8-49t27-43l53-40q-1-7-1-13.5v-27q0-6.5 1-13.5l-53-40q-21-17-27-43t8-49l47-82q14-23 39-32t50 2l62 26q11-8 23-15t24-12l9-66q4-26 23.5-44t46.5-18h94q27 0 46.5 18t23.5 44l9 66q13 5 24.5 12t22.5 15l62-26q25-11 50-2t39 32l47 82q14 23 8 49t-27 43l-53 40q1 7 1 13.5v27q0 6.5-2 13.5l53 40q21 17 27 43t-8 49l-48 82q-14 23-39 32t-50-2l-60-26q-11 8-23 15t-24 12l-9 66q-4 26-23.5 44T527-80h-94Zm49-260q58 0 99-41t41-99q0-58-41-99t-99-41q-59 0-99.5 41T342-480q0 58 40.5 99t99.5 41Z",
  };

  function icon(name, cls = "i", set = ICONS) {
    const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    svg.setAttribute("viewBox", "0 -960 960 960");
    svg.setAttribute("class", cls);
    svg.setAttribute("aria-hidden", "true");
    const path = document.createElementNS("http://www.w3.org/2000/svg", "path");
    path.setAttribute("d", set[name]);
    svg.append(path);
    return svg;
  }

  // h("tag.cls#id", {属性}, ...子节点)；字符串子节点按文本写入
  function h(tag, attrs, ...kids) {
    const [name, ...rest] = (/^[.#]/.test(tag) ? "div" + tag : tag).split(/(?=[.#])/);
    const el = document.createElement(name || "div");
    for (const part of rest) {
      if (part[0] === ".") el.classList.add(part.slice(1));
      else el.id = part.slice(1);
    }
    if (attrs !== null && attrs !== undefined && (typeof attrs !== "object" || attrs instanceof Node || Array.isArray(attrs))) {
      kids.unshift(attrs);
      attrs = null;
    }
    for (const [k, v] of Object.entries(attrs || {})) {
      if (v === false || v === null || v === undefined) continue;
      if (k.startsWith("on")) el.addEventListener(k.slice(2), v);
      else if (k === "text") el.textContent = v;
      else if (k === "style") {
        // 页面 CSP 不允许 style 属性，经 CSSOM 写入自定义属性
        for (const decl of String(v).split(";")) {
          const [prop, val] = decl.split(":");
          if (prop && val !== undefined) el.style.setProperty(prop.trim(), val.trim());
        }
      }
      else el.setAttribute(k, v === true ? "" : String(v));
    }
    for (const kid of kids.flat()) {
      if (kid === null || kid === undefined || kid === false || kid === "") continue;
      el.append(kid instanceof Node ? kid : document.createTextNode(String(kid)));
    }
    return el;
  }

  const svgEl = (tag, attrs = {}) => {
    const el = document.createElementNS("http://www.w3.org/2000/svg", tag);
    for (const [k, v] of Object.entries(attrs)) el.setAttribute(k, String(v));
    return el;
  };

  const pad = (n) => String(n).padStart(2, "0");
  function fmtTime(sec) {
    if (!sec) return "";
    const d = new Date(sec * 1000);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  function fmtDay(sec) {
    const d = new Date(sec * 1000);
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  }
  function fmtClock(sec) {
    const d = new Date(sec * 1000);
    return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  function fmtAgo(sec) {
    const diff = Date.now() / 1000 - sec;
    if (diff < 60) return "刚刚";
    if (diff < 3600) return `${Math.floor(diff / 60)} 分钟前`;
    if (diff < 86400) return `${Math.floor(diff / 3600)} 小时前`;
    if (diff < 86400 * 30) return `${Math.floor(diff / 86400)} 天前`;
    return fmtDay(sec);
  }
  const fmtMs = (ms) => fmtTime(Math.floor(ms / 1000));
  function fmtSize(n) {
    if (n < 1024) return `${n} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    if (n < 1024 ** 3) return `${(n / 1024 / 1024).toFixed(1)} MB`;
    return `${(n / 1024 ** 3).toFixed(2)} GB`;
  }
  const fmtNum = (n) => Number(n || 0).toLocaleString("zh-CN");
  function banText(ban) {
    if (!ban) return "";
    return ban.until === 0 ? "永久封禁" : `封禁至 ${fmtTime(ban.until)}`;
  }
  const KIND = { note: "笔记", folder: "文件夹", todo: "待办" };
  const REPORT_ACTION = { dismiss: "已忽略", revoke: "已撤销分享", revoke_ban: "已撤销并封禁" };
  const BAN_OPTIONS = [
    [1, "封禁 1 天"],
    [7, "封禁 7 天"],
    [30, "封禁 30 天"],
    [0, "永久封禁"],
  ];
  const DURATION = { 1: "1 天", 7: "7 天", 30: "30 天", 0: "永久" };

  // ================= 接口 =================

  class ApiErr extends Error {
    constructor(status, code, message) {
      super(message);
      this.status = status;
      this.code = code;
    }
  }

  function readResponse(status, text) {
    let data = null;
    try {
      data = JSON.parse(text);
    } catch (_) {
      data = null;
    }
    if (!data) throw new ApiErr(status, "bad_response", status >= 500 || status === 0 ? "服务暂时不可用，请稍后再试" : "服务返回了无法识别的内容");
    if (!data.ok) {
      if (status === 401 && data.code === "admin_login" && shell) {
        shell = null;
        showLogin("登录已过期，请重新登录");
      }
      throw new ApiErr(status, data.code, data.message || "请求失败");
    }
    return data;
  }

  async function api(path, body) {
    const opts = { credentials: "same-origin", cache: "no-store", headers: { Accept: "application/json" } };
    if (body !== undefined) {
      opts.method = "POST";
      opts.headers["Content-Type"] = "application/json";
      opts.headers["X-Admin"] = "1";
      opts.body = JSON.stringify(body);
    }
    let res;
    try {
      res = await fetch(API + path, opts);
    } catch (_) {
      throw new ApiErr(0, "offline", navigator.onLine ? "连不上服务器，请检查网络后重试" : "网络已断开");
    }
    return readResponse(res.status, await res.text().catch(() => ""));
  }

  // 带上传进度的写请求，头像上传用它驱动波浪进度条
  function apiUpload(path, body, onProgress) {
    return new Promise((resolve, reject) => {
      const xhr = new XMLHttpRequest();
      xhr.open("POST", API + path);
      xhr.setRequestHeader("Content-Type", "application/json");
      xhr.setRequestHeader("Accept", "application/json");
      xhr.setRequestHeader("X-Admin", "1");
      xhr.upload.onprogress = (e) => onProgress(e.lengthComputable ? e.loaded / e.total : null);
      xhr.upload.onload = () => onProgress(1, true);
      xhr.onerror = () => reject(new ApiErr(0, "offline", "连不上服务器，请检查网络后重试"));
      xhr.onload = () => {
        try {
          resolve(readResponse(xhr.status, xhr.responseText));
        } catch (e) {
          reject(e);
        }
      };
      xhr.send(JSON.stringify(body));
    });
  }

  const qs = (obj) =>
    Object.entries(obj)
      .filter(([, v]) => v !== "" && v !== null && v !== undefined)
      .map(([k, v]) => `${k}=${encodeURIComponent(v)}`)
      .join("&");

  // ================= 反馈组件 =================

  const snackbar = document.getElementById("snackbar");
  const snackText = document.getElementById("snackbar-text");
  let snackTimer = 0;
  function toast(text) {
    snackText.textContent = text;
    snackbar.hidden = false;
    snackbar.classList.remove("is-in");
    void snackbar.offsetWidth;
    snackbar.classList.add("is-in");
    clearTimeout(snackTimer);
    snackTimer = setTimeout(() => {
      snackbar.classList.remove("is-in");
      snackTimer = setTimeout(() => (snackbar.hidden = true), 220);
    }, 4000);
  }

  // M3 Expressive 变形加载指示器：多种圆润几何轮廓连续变换并旋转
  const SHAPES = [
    [[9, 0.11]],
    [[5, 0.2]],
    [[4, 0.16]],
    [[12, 0.07]],
    [[3, 0.13]],
    [[6, 0.14]],
  ];
  const SAMPLES = 72;
  function radii(spec) {
    const out = [];
    for (let i = 0; i < SAMPLES; i++) {
      const a = (i / SAMPLES) * Math.PI * 2;
      let r = 1;
      for (const [n, amp] of spec) r += amp * Math.cos(n * a);
      out.push(r);
    }
    const max = Math.max(...out);
    return out.map((r) => r / max);
  }
  const SHAPE_RADII = SHAPES.map(radii);
  function shapePath(rs, size, rot) {
    const c = size / 2;
    const pts = rs.map((r, i) => {
      const a = (i / SAMPLES) * Math.PI * 2 + rot;
      return [c + Math.cos(a) * r * c, c + Math.sin(a) * r * c];
    });
    let d = "";
    for (let i = 0; i < pts.length; i++) {
      const p0 = pts[(i - 1 + pts.length) % pts.length];
      const p1 = pts[i];
      const p2 = pts[(i + 1) % pts.length];
      const p3 = pts[(i + 2) % pts.length];
      if (i === 0) d += `M${p1[0].toFixed(2)} ${p1[1].toFixed(2)}`;
      const c1 = [p1[0] + (p2[0] - p0[0]) / 6, p1[1] + (p2[1] - p0[1]) / 6];
      const c2 = [p2[0] - (p3[0] - p1[0]) / 6, p2[1] - (p3[1] - p1[1]) / 6];
      d += `C${c1[0].toFixed(2)} ${c1[1].toFixed(2)} ${c2[0].toFixed(2)} ${c2[1].toFixed(2)} ${p2[0].toFixed(2)} ${p2[1].toFixed(2)}`;
    }
    return d + "Z";
  }
  const ease = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
  function loadingIndicator(label = "正在加载", size = 48) {
    const inner = size * 0.6;
    const svg = svgEl("svg", { viewBox: `0 0 ${inner} ${inner}`, width: inner, height: inner, "aria-hidden": "true" });
    const path = svgEl("path");
    svg.append(path);
    const el = h(".loader", { role: "progressbar", "aria-label": label, style: `--size:${size}px` }, svg);
    let start = 0;
    let raf = 0;
    const step = (ts) => {
      if (!el.isConnected) {
        cancelAnimationFrame(raf);
        return;
      }
      if (!start) start = ts;
      const t = (ts - start) / 650;
      const idx = Math.floor(t) % SHAPES.length;
      const f = ease(t % 1);
      const a = SHAPE_RADII[idx];
      const b = SHAPE_RADII[(idx + 1) % SHAPES.length];
      const mix = a.map((r, i) => r + (b[i] - r) * f);
      path.setAttribute("d", shapePath(mix, inner, (ts - start) / 1000 * 2.2 + f * 0.9));
      raf = requestAnimationFrame(step);
    };
    if (reducedMotion.matches) path.setAttribute("d", shapePath(SHAPE_RADII[0], inner, 0));
    else raf = requestAnimationFrame(step);
    return el;
  }
  const loadingBlock = (label) => h(".loading-block", loadingIndicator(label));

  // 线性波浪进度条：<progress> 承载语义，SVG 只负责画面
  function wavyProgress(label) {
    const prog = h("progress.sr-only", { max: "100", "aria-label": label });
    const svg = svgEl("svg", { class: "wave-svg", "aria-hidden": "true", preserveAspectRatio: "none" });
    const active = svgEl("path", { class: "wave-active" });
    const track = svgEl("line", { class: "wave-track" });
    const stop = svgEl("circle", { class: "wave-stop", r: 2 });
    svg.append(track, active, stop);
    const el = h(".wave", prog, svg);
    let value = null;
    let phase = 0;
    let raf = 0;
    let paused = false;
    function draw() {
      const w = el.clientWidth || 240;
      const H = 12;
      const mid = H / 2;
      svg.setAttribute("viewBox", `0 0 ${w} ${H}`);
      track.setAttribute("y1", mid);
      track.setAttribute("y2", mid);
      stop.setAttribute("cx", w - 2);
      stop.setAttribute("cy", mid);
      const amp = paused || reducedMotion.matches ? 2.2 : 2.6;
      const len = 22;
      if (value === null) {
        // 进度未知：一段波浪沿轨道往返
        const seg = w * 0.38;
        const x0 = ((phase * 0.6) % (w + seg)) - seg;
        const from = Math.max(0, x0);
        const to = Math.min(w, x0 + seg);
        active.setAttribute("d", wavePath(from, to, mid, amp, len, phase));
        track.setAttribute("x1", 0);
        track.setAttribute("x2", w);
        el.classList.add("is-indeterminate");
        return;
      }
      el.classList.remove("is-indeterminate");
      const end = Math.max(0, Math.min(1, value)) * w;
      active.setAttribute("d", end > 1 ? wavePath(0, end, mid, amp, len, phase) : "");
      const gap = end > 1 ? 4 : 0;
      track.setAttribute("x1", Math.min(w, end + gap));
      track.setAttribute("x2", w);
      track.style.opacity = end >= w - 1 ? "0" : "1";
    }
    function wavePath(from, to, mid, amp, len, ph) {
      if (to - from < 1) return "";
      let d = "";
      for (let x = from; x <= to; x += 1.5) {
        // 终点处收拢振幅，让终点稳定落在进度值上
        const tail = Math.min(1, (to - x) / 6, (x - from + 0.0001) / 6);
        const y = mid + Math.sin(((x + ph) / len) * Math.PI * 2) * amp * tail;
        d += `${d ? "L" : "M"}${x.toFixed(1)} ${y.toFixed(2)}`;
      }
      return d + `L${to.toFixed(1)} ${mid}`;
    }
    function loop() {
      if (!el.isConnected) return;
      if (!paused && !reducedMotion.matches) phase += 0.9;
      draw();
      raf = requestAnimationFrame(loop);
    }
    raf = requestAnimationFrame(loop);
    return {
      el,
      set(v) {
        value = v;
        if (v === null) prog.removeAttribute("value");
        else prog.value = Math.round(v * 100);
        draw();
      },
      pause(on) {
        paused = on;
      },
      stop() {
        cancelAnimationFrame(raf);
      },
    };
  }

  function errorBlock(message, retry) {
    const btn = h("button.btn.btn-tonal", { type: "button" }, icon("refresh"), "重试");
    btn.addEventListener("click", retry);
    return h(".state-block.is-error", { role: "alert" }, h("p.state-title", message), btn);
  }
  const emptyBlock = (title, action) => h(".state-block", h("p.state-title", title), action || null);

  // ================= 交互组件 =================

  // 连体按钮组：单选，方向键在选项间移动，选中项改变形状与填色
  // 换选常会引起整页重建，记下刚才的换选，让重建后的同一组接着播放选中动画
  let lastPick = null;
  function connectedGroup(options, current, label, onPick) {
    const group = h(".cgroup", { role: "radiogroup", "aria-label": label });
    const recent = lastPick && lastPick.label === label && Date.now() - lastPick.at < 800 ? lastPick : null;
    const buttons = options.map(([value, text]) => {
      const b = h("button.cg-btn", { type: "button", role: "radio", "aria-checked": String(value === current), tabindex: value === current ? "0" : "-1", "data-value": value }, h("span.cg-check", icon("check")), h("span", text));
      b.addEventListener("click", () => pick(value));
      if (recent && String(value) === String(recent.to) && value === current) b.classList.add("is-picked");
      if (recent && String(value) === String(recent.from) && value !== current) b.classList.add("is-unpicked");
      b.addEventListener("animationend", (e) => e.target === b && b.classList.remove("is-picked", "is-unpicked"));
      return b;
    });
    function pick(value, focus) {
      const from = group.value;
      buttons.forEach((b) => {
        const on = b.dataset.value === String(value);
        b.setAttribute("aria-checked", String(on));
        b.tabIndex = on ? 0 : -1;
        if (on && focus) b.focus();
        b.classList.remove("is-picked", "is-unpicked");
        if (String(from) === String(value)) return;
        void b.offsetWidth;
        if (on) b.classList.add("is-picked");
        else if (b.dataset.value === String(from)) b.classList.add("is-unpicked");
      });
      if (String(from) !== String(value)) lastPick = { label, from, to: value, at: Date.now() };
      group.value = value;
      if (onPick) onPick(value);
    }
    group.addEventListener("keydown", (e) => {
      const i = buttons.indexOf(document.activeElement);
      if (i < 0) return;
      let j = -1;
      if (e.key === "ArrowRight" || e.key === "ArrowDown") j = (i + 1) % buttons.length;
      else if (e.key === "ArrowLeft" || e.key === "ArrowUp") j = (i - 1 + buttons.length) % buttons.length;
      else if (e.key === "Home") j = 0;
      else if (e.key === "End") j = buttons.length - 1;
      if (j < 0) return;
      e.preventDefault();
      pick(options[j][0], true);
    });
    group.value = current;
    group.append(...buttons);
    const edge = () => {
      const over = group.scrollWidth > group.clientWidth + 1;
      group.classList.toggle("is-scroll", over);
      group.classList.toggle("at-end", over && group.scrollLeft + group.clientWidth >= group.scrollWidth - 2);
    };
    group.addEventListener("scroll", edge, { passive: true });
    if ("ResizeObserver" in window) new ResizeObserver(edge).observe(group);
    return group;
  }

  // 菜单：靠近触发项，方向键移动，Esc 或点外部关闭并把焦点还给触发项
  let openMenuState = null;
  function closeMenu(restore = true) {
    if (!openMenuState) return;
    const { menu, trigger } = openMenuState;
    openMenuState = null;
    menu.remove();
    trigger.setAttribute("aria-expanded", "false");
    document.removeEventListener("pointerdown", onOutside, true);
    if (restore) trigger.focus();
  }
  function onOutside(e) {
    if (openMenuState && !openMenuState.menu.contains(e.target) && !openMenuState.trigger.contains(e.target)) closeMenu(false);
  }
  function openMenu(trigger, items, label) {
    if (openMenuState) {
      const same = openMenuState.trigger === trigger;
      closeMenu(false);
      if (same) return;
    }
    const menu = h(".menu", { role: "menu", "aria-label": label });
    const entries = items.map(([text, run, danger]) => {
      const it = h(`button.menu-item${danger ? ".is-danger" : ""}`, { type: "button", role: "menuitem", tabindex: "-1" }, text);
      it.addEventListener("click", () => {
        closeMenu(false);
        run(trigger);
      });
      return it;
    });
    menu.append(...entries);
    menu.addEventListener("keydown", (e) => {
      const i = entries.indexOf(document.activeElement);
      if (e.key === "ArrowDown") entries[(i + 1) % entries.length].focus();
      else if (e.key === "ArrowUp") entries[(i - 1 + entries.length) % entries.length].focus();
      else if (e.key === "Home") entries[0].focus();
      else if (e.key === "End") entries[entries.length - 1].focus();
      else if (e.key === "Escape" || e.key === "Tab") {
        if (e.key === "Escape") e.stopPropagation();
        closeMenu(e.key === "Escape");
        return;
      } else return;
      e.preventDefault();
    });
    const host = trigger.closest("dialog") || document.body;
    host.append(menu);
    const r = trigger.getBoundingClientRect();
    const mw = menu.offsetWidth;
    const mh = menu.offsetHeight;
    let left = r.right - mw;
    if (left < 8) left = Math.min(r.left, innerWidth - mw - 8);
    let top = r.bottom + 4;
    if (top + mh > innerHeight - 8) top = Math.max(8, r.top - mh - 4);
    menu.style.left = `${Math.max(8, left)}px`;
    menu.style.top = `${top}px`;
    trigger.setAttribute("aria-expanded", "true");
    openMenuState = { menu, trigger };
    document.addEventListener("pointerdown", onOutside, true);
    entries[0].focus();
  }
  addEventListener("resize", () => closeMenu(false));

  // 分裂按钮：主体执行默认动作，尾部打开其他选项
  function splitButton({ text, onMain, menuLabel, items, tone = "filled" }) {
    const main = h(`button.split-main.btn-${tone}`, { type: "button" }, text);
    const more = h(`button.split-more.btn-${tone}`, { type: "button", "aria-haspopup": "menu", "aria-expanded": "false", "aria-label": menuLabel }, icon("down"));
    main.addEventListener("click", () => onMain(main));
    more.addEventListener("click", () => openMenu(more, items, menuLabel));
    more.addEventListener("keydown", (e) => {
      if (e.key === "ArrowDown") {
        e.preventDefault();
        openMenu(more, items, menuLabel);
      }
    });
    return h(".split", main, more);
  }

  function busy(btn, on) {
    btn.disabled = on;
    btn.classList.toggle("is-busy", on);
    if (on) btn.setAttribute("aria-busy", "true");
    else btn.removeAttribute("aria-busy");
  }

  // 对话框：showModal 自带焦点圈定，关闭后焦点回到打开它的按钮
  function openDialog(dialog, opener) {
    document.body.append(dialog);
    dialog.addEventListener("cancel", (e) => {
      e.preventDefault();
      if (!dialog.dataset.busy) closeDialog(dialog);
    });
    dialog.addEventListener("click", (e) => {
      if (e.target === dialog && !dialog.dataset.busy) closeDialog(dialog);
    });
    dialog._opener = opener || document.activeElement;
    dialog.showModal();
    document.body.classList.add("is-locked");
    const first = dialog.querySelector("[autofocus]") || dialog.querySelector("input, textarea, button:not([disabled])");
    if (first) first.focus();
  }
  function closeDialog(dialog) {
    closeMenu(false);
    if (dialog.classList.contains("is-closing")) return;
    // 先退出模态，页面立刻可操作；退场动画只是画面，结束后再移除节点
    dialog.close();
    dialog.classList.add("is-closing");
    if (!document.querySelector("dialog[open]:not(.is-closing)")) document.body.classList.remove("is-locked");
    const back = dialog._opener;
    const restore = () => back && back.isConnected && back.focus();
    if (reducedMotion.matches) {
      dialog.remove();
      return restore();
    }
    dialog.setAttribute("inert", "");
    dialog.show();
    restore();
    setTimeout(() => {
      dialog.close();
      dialog.remove();
    }, 160);
  }

  function field({ label, value = "", type = "text", max, multiline, autocomplete, hint, name }) {
    const id = `f${Math.random().toString(36).slice(2, 8)}`;
    const input = multiline
      ? h("textarea", { id, rows: "3", maxlength: max, name })
      : h("input", { id, type, maxlength: max, autocomplete: autocomplete || "off", name, spellcheck: "false" });
    input.value = value;
    const err = h("p.field-error", { id: `${id}e`, "aria-live": "polite" });
    const counter = max ? h("span.field-count", { "aria-hidden": "true" }) : null;
    const wrap = h(".field", h("label", { for: id }, label), input, h(".field-foot", hint ? h("span.field-hint", hint) : h("span"), counter), err);
    const upd = () => {
      if (counter) counter.textContent = `${[...input.value].length}/${max}`;
    };
    input.addEventListener("input", () => {
      upd();
      setInvalid(wrap, "");
    });
    upd();
    wrap.input = input;
    return wrap;
  }
  function setInvalid(wrap, message) {
    const err = wrap.querySelector(".field-error");
    err.textContent = message;
    wrap.classList.toggle("is-invalid", !!message);
    if (message) {
      wrap.input.setAttribute("aria-invalid", "true");
      wrap.input.setAttribute("aria-describedby", err.id);
    } else {
      wrap.input.removeAttribute("aria-invalid");
      wrap.input.removeAttribute("aria-describedby");
    }
  }

  // 确认对话框：run 抛错时就地显示原因并保持可重试
  function confirmDialog({ title, text, confirm, danger, extra, run, opener }) {
    const msg = h("p.dialog-error", { role: "alert" });
    msg.hidden = true;
    const cancel = h("button.btn.btn-text", { type: "button" }, "取消");
    const ok = h(`button.btn.${danger ? "btn-danger" : "btn-filled"}`, { type: "button" }, confirm);
    const dialog = h("dialog.dialog", { "aria-labelledby": "dlg-t" }, h(".dialog-body", h("h2.dialog-title#dlg-t", title), text ? h("p.dialog-text", text) : null, extra || null, msg, h(".dialog-actions", cancel, ok)));
    cancel.addEventListener("click", () => closeDialog(dialog));
    ok.addEventListener("click", async () => {
      busy(ok, true);
      cancel.disabled = true;
      dialog.dataset.busy = "1";
      msg.hidden = true;
      try {
        const keep = await run();
        delete dialog.dataset.busy;
        if (keep !== false) closeDialog(dialog);
        else {
          busy(ok, false);
          cancel.disabled = false;
        }
      } catch (e) {
        delete dialog.dataset.busy;
        busy(ok, false);
        cancel.disabled = false;
        if (e.code === "admin_login") return closeDialog(dialog);
        msg.textContent = e.message;
        msg.hidden = false;
      }
    });
    openDialog(dialog, opener);
    if (!extra || !extra.querySelector("input,textarea,button")) (danger ? cancel : ok).focus();
    return dialog;
  }

  function banDialog(user, days, opener, after) {
    const reason = field({ label: "原因", max: 100, hint: "用户登录时会看到" });
    const extra = h("div", reason);
    confirmDialog({
      title: days === 0 ? `永久封禁 ${user.nickname}？` : `封禁 ${user.nickname} ${days} 天？`,
      text: "封禁后立即退出所有设备，不能登录和同步，公开的分享页暂停访问。",
      confirm: days === 0 ? "永久封禁" : `封禁 ${days} 天`,
      danger: true,
      extra,
      opener,
      run: async () => {
        const d = await api("/user/ban", { id: user.id, days, reason: reason.input.value.trim() });
        toast(days === 0 ? "已永久封禁" : `已封禁 ${days} 天`);
        after(d.user);
      },
    });
  }

  // 头像：图片按接口读取，没有就用昵称首字
  function avatar(u, size = "") {
    const name = (u.nickname || "喵").trim().slice(0, 1) || "喵";
    const el = h(`span.avatar${size ? `.avatar-${size}` : ""}`, { "aria-hidden": "true" });
    el.style.setProperty("--hue", String((u.id * 47) % 360));
    if (u.hasAvatar) {
      const img = h("img", { alt: "", src: `${API}/user/avatar?id=${u.id}&v=${u.avatarVer}`, loading: "lazy", decoding: "async" });
      img.addEventListener("error", () => img.replaceWith(document.createTextNode(name)));
      el.append(img);
    } else el.textContent = name;
    return el;
  }

  // 浮动工具栏：选中条目后从底部升起，Esc 清空选择；内容往下滑时下潜，往回滑时浮上来
  function floatingToolbar(host, onClear, getChecks) {
    const count = h("span.ft-count", { "aria-live": "polite" });
    const clear = h("button.icon-btn", { type: "button", "aria-label": "取消选择" }, icon("close"));
    clear.addEventListener("click", onClear);
    const all = h("button.btn.btn-text.ft-all", { type: "button", "aria-label": "全选" }, icon("selectAll"), h("span.ft-all-text", "全选"));
    all.addEventListener("click", () => {
      getChecks()
        .filter((c) => !c.checked)
        .forEach((c) => {
          c.checked = true;
          c.dispatchEvent(new Event("change"));
        });
    });
    const actions = h(".ft-actions");
    const bar = h(".ftoolbar", { role: "toolbar", "aria-label": "批量操作" }, clear, count, all, actions);
    bar.hidden = true;
    const stage = shell && shell.stage;
    let lastTop = stage ? stage.scrollTop : 0;
    const onScroll = () => {
      if (!bar.isConnected) return stage.removeEventListener("scroll", onScroll);
      const top = stage.scrollTop;
      const atEnd = top + stage.clientHeight >= stage.scrollHeight - 8;
      if (atEnd || top < 24) bar.classList.remove("is-dive");
      else if (Math.abs(top - lastTop) > 6) {
        bar.classList.toggle("is-dive", top > lastTop && !bar.contains(document.activeElement));
      } else return;
      lastTop = top;
    };
    if (stage) stage.addEventListener("scroll", onScroll, { passive: true });
    bar.addEventListener("focusin", () => bar.classList.remove("is-dive"));
    bar.addEventListener("keydown", (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        onClear();
      }
    });
    host.append(bar);
    return {
      bar,
      update(n, build) {
        const was = !bar.hidden;
        if (!n) {
          if (!was) return;
          bar.classList.remove("is-in");
          if (bar.contains(document.activeElement) && shell) shell.main.focus();
          setTimeout(() => {
            if (!bar.classList.contains("is-in")) bar.hidden = true;
          }, reducedMotion.matches ? 0 : 180);
          return;
        }
        count.textContent = `已选 ${n} 条`;
        all.hidden = n >= getChecks().length;
        actions.replaceChildren(...build());
        if (!was) bar.classList.remove("is-dive");
        bar.hidden = false;
        requestAnimationFrame(() => bar.classList.add("is-in"));
      },
    };
  }

  // 分页列表：首屏加载用指示器，失败可重试，追加页保留已有内容
  function pagedList({ container, fetchPage, renderRow, emptyText, listTag = "ul", listClass = "rows", onLoaded, onError, head }) {
    let page = 0;
    let shown = 0;
    let token = 0;
    const list = h(`${listTag}.${listClass}`);
    const foot = h(".list-foot");
    async function load(reset) {
      const my = ++token;
      if (reset) {
        page = 0;
        shown = 0;
        container.replaceChildren(loadingBlock());
      } else {
        foot.replaceChildren(loadingIndicator("正在加载更多", 36));
      }
      try {
        const d = await fetchPage(page);
        if (my !== token) return;
        if (reset) {
          list.replaceChildren();
          container.replaceChildren(d.total ? h(".plist", head || null, list, foot) : emptyBlock(typeof emptyText === "function" ? emptyText() : emptyText));
        }
        d.rows.forEach((r) => list.append(renderRow(r)));
        shown += d.rows.length;
        foot.replaceChildren(h("span.list-count", `共 ${fmtNum(d.total)} 条`));
        if (shown < d.total) {
          const more = h("button.btn.btn-tonal", { type: "button" }, `再加载 ${Math.min(30, d.total - shown)} 条`);
          more.addEventListener("click", () => {
            page += 1;
            load(false);
          });
          foot.append(more);
        }
        if (onLoaded) onLoaded(d, reset);
      } catch (e) {
        if (my !== token || e.code === "admin_login") return;
        if (reset && onError) onError(e);
        if (reset) container.replaceChildren(errorBlock(e.message, () => load(true)));
        else {
          const retry = h("button.btn.btn-text", { type: "button" }, "加载失败，重试");
          retry.addEventListener("click", () => load(false));
          foot.replaceChildren(retry);
        }
      }
    }
    load(true);
    return { reload: () => load(true), list };
  }

  function searchBox(placeholder, value, onSearch) {
    const input = h("input", { type: "search", placeholder, "aria-label": placeholder, enterkeyhint: "search", autocomplete: "off" });
    input.value = value;
    let timer = 0;
    let composing = false;
    input.addEventListener("compositionstart", () => (composing = true));
    input.addEventListener("compositionend", () => {
      composing = false;
      input.dispatchEvent(new Event("input"));
    });
    input.addEventListener("input", () => {
      if (composing) return;
      clearTimeout(timer);
      timer = setTimeout(() => onSearch(input.value.trim()), 320);
    });
    const clear = h("button.icon-btn.search-clear", { type: "button", "aria-label": "清空搜索", hidden: !value }, icon("close"));
    const syncClear = () => (clear.hidden = !input.value);
    input.addEventListener("input", syncClear);
    clear.addEventListener("click", () => {
      input.value = "";
      syncClear();
      clearTimeout(timer);
      onSearch("");
      input.focus();
    });
    const form = h("form.search", { role: "search" }, icon("search"), input, clear);
    form.addEventListener("submit", (e) => {
      e.preventDefault();
      clearTimeout(timer);
      onSearch(input.value.trim());
    });
    form.input = input;
    return form;
  }

  // ================= 登录 =================

  let shell = null;

  function showLogin(message) {
    closeMenu(false);
    document.querySelectorAll("dialog[open]").forEach((d) => {
      d.close();
      d.remove();
    });
    document.body.classList.remove("is-locked");
    document.title = "登录 喵记后台";
    const user = field({ label: "账号", autocomplete: "username", name: "username" });
    const pw = field({ label: "密码", type: "password", autocomplete: "current-password", name: "password" });
    const err = h("p.login-error", { role: "alert" });
    err.hidden = !message;
    err.textContent = message || "";
    const submit = h("button.btn.btn-filled.btn-lg", { type: "submit" }, "登录");
    const mark = h(".login-mark", { "aria-hidden": "true" }, h("img", { src: "/assets/img/icon-256.webp", alt: "", width: "72", height: "72" }));
    const form = h("form.login-form", { novalidate: true }, mark, h("h1.login-title", "喵记后台"), h("p.login-sub", "管理员账号登录"), user, pw, err, submit);
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      setInvalid(user, "");
      setInvalid(pw, "");
      if (!user.input.value.trim()) return setInvalid(user, "请输入账号"), user.input.focus();
      if (!pw.input.value) return setInvalid(pw, "请输入密码"), pw.input.focus();
      busy(submit, true);
      err.hidden = true;
      try {
        await api("/login", { username: user.input.value.trim(), password: pw.input.value });
        pw.input.value = "";
        start();
      } catch (ex) {
        busy(submit, false);
        err.textContent = ex.message;
        err.hidden = false;
        if (ex.code === "bad_login") {
          pw.input.select();
          pw.input.focus();
        }
      }
    });
    app.replaceChildren(h("main.login", h(".login-art", { "aria-hidden": "true" }), form));
    app.removeAttribute("aria-busy");
    user.input.focus();
  }

  // ================= 外壳与路由 =================

  const NAV = [
    ["overview", "#/", "概览", "overview"],
    ["users", "#/users", "用户", "users"],
    ["reports", "#/reports", "举报", "report"],
    ["shares", "#/shares", "分享", "share"],
    ["items", "#/items", "云数据", "cloud"],
    ["logs", "#/logs", "记录", "log"],
  ];
  const TITLES = { overview: "概览", users: "用户", reports: "举报", shares: "分享", items: "云数据", logs: "操作记录", settings: "设置" };
  const VIEWS = {};

  function parseRoute() {
    const raw = location.hash.replace(/^#/, "") || "/";
    const [path, query] = raw.split("?");
    const parts = path.split("/").filter(Boolean);
    const params = Object.fromEntries(new URLSearchParams(query || ""));
    const name = TITLES[parts[0]] ? parts[0] : "overview";
    return { name, id: parts[1] || "", params };
  }
  const go = (hash) => {
    if (location.hash === hash) render();
    else location.hash = hash;
  };

  function buildShell(user) {
    // 手机和电脑共用同一条侧栏：只放图标，名称交给读屏和悬停提示，当前页标题写在顶栏
    const navLink = ([key, href, label, ic]) => {
      const badge = key === "reports" ? h("span.nav-badge", { hidden: true }) : null;
      return h("a.rail-item", { href, "data-key": key, "data-label": label, "aria-label": label }, h("span.nav-ind", icon(ic, "i i-line"), icon(ic, "i i-fill", ICONS_FILL), badge));
    };
    const rail = h(
      "nav.rail",
      { "aria-label": "后台导航" },
      h("a.rail-brand", { href: "#/", "aria-label": "喵记后台首页" }, h("img", { src: "/assets/img/icon-256.webp", alt: "", width: "44", height: "44" })),
      h(".rail-items", NAV.map(navLink)),
      h(".rail-foot", navLink(["settings", "#/settings", "设置", "settings"])),
    );
    // 顶栏：标题下面一行写当前页面的实时摘要，第二行放本页的搜索与筛选；内容滚动后顶栏换成容器色并收紧标题
    const title = h("h1.topbar-title");
    const tools = h(".topbar-tools");
    const topbar = h("header.topbar", h(".topbar-head", title), tools);
    const main = h("main.main", { tabindex: "-1" });
    const stage = h(".stage", topbar, main);
    const frame = h(".frame", rail, stage);
    // 顶栏高度会随摘要与工具换行变化，写进变量供下方吸顶元素对齐
    if ("ResizeObserver" in window) new ResizeObserver(() => stage.style.setProperty("--top-h", `${topbar.offsetHeight}px`)).observe(topbar);
    let raised = false;
    stage.addEventListener(
      "scroll",
      () => {
        const on = stage.scrollTop > 8;
        if (on !== raised) topbar.classList.toggle("is-raised", (raised = on));
      },
      { passive: true },
    );
    app.replaceChildren(frame);
    app.removeAttribute("aria-busy");
    return { frame, stage, main, title, tools, topbar, user, navs: [...frame.querySelectorAll("[data-key]")], badges: [...frame.querySelectorAll(".nav-badge")] };
  }

  // 页面摘要与工具：每页按自己的数据写一句话，不写就留空
  function setSub() {}
  function setTools(...nodes) {
    if (!shell) return;
    shell.tools.replaceChildren(...nodes.flat().filter(Boolean));
    shell.topbar.classList.toggle("has-tools", shell.tools.childElementCount > 0);
  }

  async function doLogout() {
    try {
      await fetch(`${API}/logout`, { method: "POST", credentials: "same-origin", headers: { "X-Admin": "1" } });
    } catch (_) {
      // 网络失败时会话仍会按时过期，这里照常回到登录页
    }
    shell = null;
    showLogin("");
  }

  let pendingReports = 0;
  function setBadge(n) {
    pendingReports = n;
    if (!shell) return;
    shell.badges.forEach((b) => {
      b.hidden = !n;
      b.textContent = n > 99 ? "99+" : String(n);
    });
    shell.navs
      .filter((a) => a.dataset.key === "reports")
      .forEach((a) => a.setAttribute("aria-label", n ? `举报，${n} 条待处理` : "举报"));
  }
  async function refreshBadge() {
    try {
      setBadge((await api("/reports")).total);
    } catch (_) {
      // 角标只是提示，失败不打断当前页面
    }
  }

  // 换页走淡出再淡入：旧页先轻轻退下，新页从下方浮上来；同一页内（如列表进详情）不整页过渡
  let lastRoute = "";
  let swapToken = 0;
  let swapTimer = 0;
  function render() {
    if (!shell) return;
    closeMenu(false);
    const route = parseRoute();
    shell.navs.forEach((a) => {
      const on = a.dataset.key === route.name;
      a.classList.toggle("is-active", on);
      if (on) a.setAttribute("aria-current", "page");
      else a.removeAttribute("aria-current");
    });
    const sameView = lastRoute === route.name;
    const first = !lastRoute;
    lastRoute = route.name;
    const main = shell.main;
    const show = () => {
      shell.title.textContent = TITLES[route.name];
      document.title = `${TITLES[route.name]} 喵记后台`;
      shell.frame.dataset.view = route.name;
      main.classList.remove("is-leaving");
      shell.tools.classList.remove("is-leaving");
      if (!sameView) {
        setSub("");
        setTools();
      }
      VIEWS[route.name](route, sameView);
      if (sameView) return;
      shell.stage.scrollTo({ top: 0 });
      main.focus({ preventScroll: true });
      if (reducedMotion.matches) return;
      main.classList.remove("is-entering");
      void main.offsetWidth;
      main.classList.add("is-entering");
      main.addEventListener("animationend", (e) => e.target === main && main.classList.remove("is-entering"), { once: true });
      for (const el of [shell.title, shell.tools]) {
        el.classList.remove("is-entering");
        void el.offsetWidth;
        el.classList.add("is-entering");
      }
    };
    clearTimeout(swapTimer);
    const my = ++swapToken;
    if (sameView || first || reducedMotion.matches) return show();
    main.classList.remove("is-entering");
    main.classList.add("is-leaving");
    shell.tools.classList.add("is-leaving");
    swapTimer = setTimeout(() => my === swapToken && show(), 110);
  }

  async function start() {
    app.setAttribute("aria-busy", "true");
    if (!app.firstChild) app.append(h(".boot", loadingBlock("正在打开后台")));
    try {
      const me = await api("/me");
      shell = buildShell(me.user);
      lastRoute = "";
      render();
      refreshBadge();
    } catch (e) {
      if (e.status === 401) showLogin("");
      else app.replaceChildren(h(".boot", errorBlock(e.message, () => start())));
      app.removeAttribute("aria-busy");
    }
  }
  addEventListener("hashchange", render);

  // ================= 概览 =================

  VIEWS.overview = () => {
    const m = shell.main;
    const box = h(".overview-box", loadingBlock("正在读取概览"));
    m.replaceChildren(box);
    // 结果回来时若已切到别的页面，box 已不在文档里，直接丢弃
    Promise.all([api("/stats"), api("/logs?page=0")])
      .then(([s, lg]) => {
        if (!box.isConnected) return;
        setBadge(s.pendingReports);
        box.replaceChildren(overviewView(s, lg.logs.slice(0, 6)));
      })
      .catch((e) => {
        if (box.isConnected && e.code !== "admin_login") box.replaceChildren(errorBlock(e.message, () => VIEWS.overview()));
      });
  };

  const WEEK = ["日", "一", "二", "三", "四", "五", "六"];
  function overviewView(s, logs) {
    const pending = s.pendingReports;
    const today = s.signups.length ? s.signups[s.signups.length - 1].users : 0;
    const d = new Date();
    setSub(`${d.getMonth() + 1} 月 ${d.getDate()} 日 星期${WEEK[d.getDay()]}，今天新注册 ${fmtNum(today)} 人`);

    // 值班区：待处理数字放在九瓣饼干形里，有待办时用第三色提醒，清空后退回安静的表面色。
    // 只留一句结论和下一步：有举报时“去处理”，没有举报但有人被封禁时给一个进封禁名单的入口
    const action = pending
      ? h("a.btn.btn-filled.btn-lg.duty-go", { href: "#/reports" }, "去处理")
      : s.banned
        ? h("a.btn.btn-tonal.duty-link", { href: "#/users?filter=banned" }, "封禁名单")
        : null;
    const duty = h(
      `section.duty${pending ? ".has-work" : ""}${action ? "" : ".is-calm"}`,
      { "aria-labelledby": "duty-t" },
      h(".duty-shape", { "aria-hidden": "true" }, h("span.duty-num", { "data-len": String(Math.min(4, (pending > 999 ? "999+" : String(pending)).length)) }, pending > 999 ? "999+" : String(pending))),
      h(
        ".duty-text",
        h("p.duty-eyebrow", "值班"),
        h("h2.duty-label#duty-t", pending ? [h("span.sr-only", `${pending} `), "条举报待处理"] : "举报都处理完了"),
        action ? h(".duty-acts", action) : null,
      ),
    );

    // 四个读数：名字在上、大数字压在底边，四块拼成一组，只有外侧四个角是大圆角
    const tile = (label, value, note, href, tone) =>
      h(`a.tile${tone ? `.t-${tone}` : ""}`, { href }, h("span.tile-label", label), h("span.tile-num", value));
    const tiles = h(
      "section.tiles",
      { "aria-label": "主要数字" },
      tile("用户", fmtNum(s.users), `近 7 天新增 ${fmtNum(s.newUsers7d)}`, "#/users", "primary"),
      tile("有效分享", fmtNum(s.activeShares), `历史共 ${fmtNum(s.shares)} 条`, "#/shares"),
      tile("笔记", fmtNum(s.notes), `待办 ${fmtNum(s.todos)} 条`, "#/items?kind=note"),
      tile("附件与头像", fmtSize(s.storage), `${fmtNum(s.online)} 位用户有在线设备`, "#/items"),
    );

    // 两周注册柱形图：每根柱子能聚焦，悬停或聚焦时浮出当天人数
    const max = Math.max(1, ...s.signups.map((x) => x.users));
    const total14 = s.signups.reduce((a, x) => a + x.users, 0);
    const bars = h(
      "ol.chart",
      { "aria-label": "近 14 天每日注册" },
      s.signups.map((x, i) =>
        h(
          `li.bar${i === s.signups.length - 1 ? ".is-today" : ""}${x.users ? "" : ".is-zero"}`,
          { style: `--v:${x.users / max}`, tabindex: "0", "aria-label": `${x.day} 注册 ${x.users} 人` },
          h("span.bar-col", { "aria-hidden": "true" }, h("span.bar-val", String(x.users))),
          h(`span.bar-day${(s.signups.length - 1 - i) % 4 === 0 ? ".k4" : ""}`, { "aria-hidden": "true" }, i === s.signups.length - 1 ? "今天" : (s.signups.length - 1 - i) % 2 === 0 ? x.day : ""),
        ),
      ),
    );
    const growth = h(
      "section.growth",
      { "aria-labelledby": "growth-t" },
      h(".growth-head", h("h2.section-title#growth-t", "近 14 天注册"), h("p.growth-sum", h("span", fmtNum(total14)), " 人")),
      bars,
    );

    const recent = h(
      "section.recent",
      { "aria-labelledby": "recent-t" },
      h(".recent-head", h("h2.section-title#recent-t", "最近操作"), h("a.btn.btn-text", { href: "#/logs" }, "全部记录")),
      logs.length ? h("ol.timeline.is-short", logs.map((l) => logRow(l, true))) : emptyBlock("还没有操作记录"),
    );
    return h(".overview", duty, tiles, growth, recent);
  }

  // ================= 用户 =================

  const usersState = { q: "", filter: "all" };
  let usersList = null;

  VIEWS.users = (route, sameView) => {
    const m = shell.main;
    if (route.params.filter) usersState.filter = route.params.filter === "banned" ? "banned" : "all";
    if (!sameView || !m.querySelector(".users")) {
      const listBox = h(".users-list-box");
      const search = searchBox("搜索邮箱、昵称或编号", usersState.q, (v) => {
        usersState.q = v;
        usersList.reload();
      });
      const filter = connectedGroup([["all", "全部"], ["banned", "封禁中"]], usersState.filter, "用户筛选", (v) => {
        usersState.filter = v;
        usersList.reload();
      });
      const pane = h("section.dossier-pane", { "aria-label": "用户详情" });
      const listPane = h("section.users-list", { "aria-label": "用户列表" }, h(".pane-tools", search, filter), listBox);
      m.replaceChildren(h(".users", listPane, pane));
      usersList = pagedList({
        container: listBox,
        emptyText: () => (usersState.q ? "没有找到匹配的用户" : usersState.filter === "banned" ? "没有封禁中的用户" : "还没有用户"),
        fetchPage: async (page) => {
          const d = await api(`/users?${qs({ q: usersState.q, filter: usersState.filter === "banned" ? "banned" : "", page })}`);
          return { rows: d.users, total: d.total };
        },
        renderRow: userRow,
        onLoaded: (d) => setSub(usersState.q ? `搜索到 ${fmtNum(d.total)} 位用户` : usersState.filter === "banned" ? `${fmtNum(d.total)} 位用户封禁中` : `共 ${fmtNum(d.total)} 位用户`),
        onError: () => setSub(""),
      });
    }
    const wrap = m.querySelector(".users");
    // 窄屏上列表和详情是两层：进详情从右侧推入，返回时列表从左侧回来
    const had = wrap.classList.contains("has-detail");
    wrap.classList.toggle("has-detail", !!route.id);
    if (sameView && had !== !!route.id && compact.matches && !reducedMotion.matches) {
      const target = route.id ? wrap.querySelector(".dossier-pane") : wrap.querySelector(".users-list");
      target.classList.remove("push-in", "push-back");
      void target.offsetWidth;
      target.classList.add(route.id ? "push-in" : "push-back");
    }
    wrap.querySelectorAll(".user-row").forEach((a) => {
      if (a.dataset.id === route.id) a.setAttribute("aria-current", "true");
      else a.removeAttribute("aria-current");
    });
    const pane = wrap.querySelector(".dossier-pane");
    if (route.id) renderDossier(pane, route.id);
    else pane.replaceChildren(h(".dossier-empty", h("p", "从左侧选择一位用户")));
  };

  function userRow(u) {
    const id = String(u.id);
    const a = h(
      "a.user-row",
      { href: `#/users/${id}`, "data-id": id },
      avatar(u),
      h(".ur-main", h("span.ur-name", u.nickname), h("span.ur-mail", u.email)),
      h(".ur-side", u.ban ? h("span.tag.tag-error", u.ban.until === 0 ? "永久封禁" : "封禁中") : h("span.ur-count", `${u.notes} 篇`), h("span.ur-id", `#${id}`)),
    );
    if (parseRoute().id === id) a.setAttribute("aria-current", "true");
    return h("li", a);
  }

  function patchUserRow(u) {
    const old = shell && shell.main.querySelector(`.user-row[data-id="${u.id}"]`);
    if (old) old.parentElement.replaceWith(userRow(u));
  }

  let dossierToken = 0;
  async function renderDossier(pane, id) {
    const my = ++dossierToken;
    pane.replaceChildren(loadingBlock("正在读取用户"));
    try {
      const d = await api(`/user?id=${encodeURIComponent(id)}`);
      if (my !== dossierToken) return;
      drawDossier(pane, d.user);
    } catch (e) {
      if (my !== dossierToken || e.code === "admin_login") return;
      pane.replaceChildren(e.status === 404 ? emptyBlock("这位用户不存在或已删除", h("a.btn.btn-tonal", { href: "#/users" }, "返回列表")) : errorBlock(e.message, () => renderDossier(pane, id)));
    }
  }

  function drawDossier(pane, u) {
    const refresh = (nu) => {
      patchUserRow(nu);
      drawDossier(pane, nu);
    };
    const back = h("a.icon-btn.dossier-back", { href: "#/users", "aria-label": "返回用户列表" }, icon("back"));

    // 主操作：未封禁时是「封禁 7 天」分裂按钮，封禁中则直接解除
    let primary;
    if (u.ban) {
      primary = h("button.btn.btn-filled", { type: "button" }, "解除封禁");
      primary.addEventListener("click", (e) =>
        confirmDialog({
          title: `解除 ${u.nickname} 的封禁？`,
          text: "解除后可以立即登录和同步，分享页恢复访问。",
          confirm: "解除封禁",
          opener: e.currentTarget,
          run: async () => {
            const r = await api("/user/unban", { id: u.id });
            toast("已解除封禁");
            refresh(r.user);
          },
        }),
      );
    } else {
      primary = splitButton({
        text: "封禁 7 天",
        tone: "danger",
        onMain: (btn) => banDialog(u, 7, btn, refresh),
        menuLabel: "选择封禁时长",
        items: BAN_OPTIONS.map(([days, text]) => [text, (t) => banDialog(u, days, t.closest(".split").querySelector(".split-main"), refresh), days === 0]),
      });
    }
    const kick = h("button.btn.btn-tonal", { type: "button", disabled: u.devices.length === 0 }, icon("devices"), "强制下线");
    kick.addEventListener("click", (e) =>
      confirmDialog({
        title: `让 ${u.nickname} 在所有设备上退出？`,
        text: `当前登录 ${u.devices.length} 台设备，需要重新输入密码登录。`,
        confirm: "全部下线",
        opener: e.currentTarget,
        run: async () => {
          const r = await api("/user/logout", { id: u.id });
          toast(`已让 ${r.devices} 台设备下线`);
          refresh(r.user);
        },
      }),
    );

    const status = u.ban
      ? h(".ban-strip", { role: "note" }, icon("block"), h("div", h("p.ban-title", banText(u.ban)), u.ban.reason ? h("p.ban-reason", `原因：${u.ban.reason}`) : null))
      : null;

    const hero = h(
      "header.dossier-hero",
      back,
      avatarEditor(u, refresh),
      h(".hero-text", h("h2.hero-name", u.nickname), h("p.hero-mail", u.email), h("p.hero-meta", h("span", `#${u.id}`), h("span", `${fmtDay(u.created)} 注册`))),
      h(".hero-actions", primary, kick),
    );

    const it = u.items || {};
    const live = (k) => (it[k] ? it[k].live : 0);
    const dead = (k) => (it[k] ? it[k].deleted : 0);
    const figure = (num, label, href) => h("a.fig", { href }, h("span.fig-num", fmtNum(num)), h("span.fig-label", label));
    const deletedTotal = dead("note") + dead("folder") + dead("todo");
    const figures = h(
      "section.dossier-figs",
      { "aria-label": "数据" },
      figure(live("note"), "笔记", `#/items?uid=${u.id}&kind=note`),
      figure(live("folder"), "文件夹", `#/items?uid=${u.id}&kind=folder`),
      figure(live("todo"), "待办", `#/items?uid=${u.id}&kind=todo`),
      figure(u.shares, "分享", `#/shares?uid=${u.id}`),
      figure(u.reports, "被举报", `#/shares?uid=${u.id}&filter=reported`),
      h(".fig.is-static", h("span.fig-num", fmtSize(u.storage)), h("span.fig-label", "附件")),
      deletedTotal ? figure(deletedTotal, "已删除", `#/items?uid=${u.id}&deleted=1`) : null,
    );

    const devices = h(
      "section.block",
      { "aria-labelledby": "dev-t" },
      h("h3.block-title#dev-t", "登录设备"),
      u.devices.length
        ? h("ul.device-list", u.devices.map((d) => h("li", icon("devices"), h("span.dev-name", d.device), h("span.dev-exp", `${fmtDay(d.expires)} 到期`))))
        : h("p.block-empty", "没有在线设备"),
    );

    const pane2 = h(".dossier-cols", h(".dossier-col", profileBlock(u, refresh), devices), h(".dossier-col", sharesBlock(u), dangerBlock(u)));
    pane.replaceChildren(h("article.dossier", hero, status, figures, pane2));
  }

  function avatarEditor(u, refresh) {
    const btn = h("button.avatar-edit", { type: "button", "aria-label": `${u.nickname} 的头像，点击更换或移除`, "aria-haspopup": "menu", "aria-expanded": "false" }, avatar(u, "xl"), h("span.avatar-badge", icon("edit")));
    const file = h("input.sr-only", { type: "file", accept: "image/jpeg,image/png,image/webp", tabindex: "-1", "aria-hidden": "true" });
    file.addEventListener("change", () => {
      const f = file.files[0];
      file.value = "";
      if (f) uploadAvatar(u, f, btn, refresh);
    });
    const items = [["上传新头像", () => file.click()]];
    if (u.hasAvatar)
      items.push([
        "移除头像",
        (t) =>
          confirmDialog({
            title: "移除这个头像？",
            text: "用户的 App 会改为显示昵称首字。",
            confirm: "移除",
            danger: true,
            opener: t,
            run: async () => {
              const r = await api("/user/avatar", { id: u.id, remove: true });
              toast("头像已移除");
              refresh(r.user);
            },
          }),
        true,
      ]);
    btn.addEventListener("click", () => openMenu(btn, items, "头像"));
    return h(".avatar-wrap", btn, file);
  }

  function uploadAvatar(u, f, opener, refresh) {
    const status = h("p.upload-status", { "aria-live": "polite" });
    const msg = h("p.dialog-error", { role: "alert" });
    msg.hidden = true;
    const prog = wavyProgress("头像上传进度");
    const preview = h("img.upload-preview", { alt: "" });
    const url = URL.createObjectURL(f);
    preview.src = url;
    const close = h("button.btn.btn-text", { type: "button" }, "关闭");
    const retry = h("button.btn.btn-filled", { type: "button", hidden: true }, "重试");
    const dialog = h("dialog.dialog", { "aria-labelledby": "up-t" }, h(".dialog-body", h("h2.dialog-title#up-t", `更换 ${u.nickname} 的头像`), h(".upload-row", preview, h(".upload-meta", h("p.upload-name", f.name), h("p.upload-size", fmtSize(f.size)))), prog.el, status, msg, h(".dialog-actions", close, retry)));
    close.addEventListener("click", () => closeDialog(dialog));
    const cleanup = () => URL.revokeObjectURL(url);
    dialog.addEventListener("close", cleanup);
    if (f.size > 2 * 1024 * 1024) {
      prog.el.hidden = true;
      msg.textContent = `图片有 ${fmtSize(f.size)}，头像不能超过 2 MB`;
      msg.hidden = false;
      openDialog(dialog, opener);
      return;
    }
    async function send() {
      retry.hidden = true;
      msg.hidden = true;
      prog.el.hidden = false;
      prog.pause(false);
      prog.set(0);
      status.textContent = "正在上传";
      dialog.dataset.busy = "1";
      close.disabled = true;
      try {
        const b64 = await new Promise((resolve, reject) => {
          const fr = new FileReader();
          fr.onload = () => resolve(String(fr.result).split(",")[1] || "");
          fr.onerror = () => reject(new ApiErr(0, "read", "读取图片失败，请重新选择"));
          fr.readAsDataURL(f);
        });
        const r = await apiUpload("/user/avatar", { id: u.id, image: b64 }, (v, done) => {
          if (done) {
            prog.set(null);
            status.textContent = "上传完成，正在保存";
          } else prog.set(v);
        });
        prog.set(1);
        prog.pause(true);
        status.textContent = "";
        delete dialog.dataset.busy;
        toast("头像已更换");
        closeDialog(dialog);
        refresh(r.user);
      } catch (e) {
        delete dialog.dataset.busy;
        close.disabled = false;
        prog.pause(true);
        prog.el.hidden = true;
        status.textContent = "";
        if (e.code === "admin_login") return;
        msg.textContent = e.message;
        msg.hidden = false;
        if (e.code !== "bad_image" && e.code !== "too_large") retry.hidden = false;
      }
    }
    retry.addEventListener("click", send);
    openDialog(dialog, opener);
    send();
  }

  function profileBlock(u, refresh) {
    const nick = field({ label: "昵称", value: u.nickname, max: 20 });
    const bio = field({ label: "签名", value: u.bio, max: 60, multiline: true });
    const save = h("button.btn.btn-filled", { type: "submit", disabled: true }, "保存资料");
    const reset = h("button.btn.btn-text", { type: "button", hidden: true }, "还原");
    const dirty = () => {
      const changed = nick.input.value.trim() !== u.nickname || bio.input.value.trim() !== u.bio;
      save.disabled = !changed;
      reset.hidden = !changed;
    };
    nick.input.addEventListener("input", dirty);
    bio.input.addEventListener("input", dirty);
    reset.addEventListener("click", () => {
      nick.input.value = u.nickname;
      bio.input.value = u.bio;
      nick.input.dispatchEvent(new Event("input"));
      bio.input.dispatchEvent(new Event("input"));
      nick.input.focus();
    });
    const form = h("form.block.profile", { "aria-labelledby": "pf-t", novalidate: true }, h("h3.block-title#pf-t", "资料"), nick, bio, h(".form-actions", reset, save));
    form.addEventListener("submit", async (e) => {
      e.preventDefault();
      const n = nick.input.value.trim();
      if (!n) return setInvalid(nick, "昵称不能为空"), nick.input.focus();
      if ([...n].length > 20) return setInvalid(nick, "昵称最多 20 个字符"), nick.input.focus();
      busy(save, true);
      try {
        const r = await api("/user/update", { id: u.id, nickname: n, bio: bio.input.value.trim() });
        toast("资料已保存");
        refresh(r.user);
      } catch (ex) {
        busy(save, false);
        if (ex.code === "admin_login") return;
        if (ex.code === "bad_nickname") setInvalid(nick, ex.message);
        else if (ex.code === "bad_bio") setInvalid(bio, ex.message);
        else toast(ex.message);
      }
    });
    return form;
  }

  function sharesBlock(u) {
    const box = h(".mini-list");
    const sec = h("section.block", { "aria-labelledby": "sh-t" }, h(".block-head", h("h3.block-title#sh-t", "分享"), u.shares ? h("a.btn.btn-text", { href: `#/shares?uid=${u.id}` }, "全部") : null), box);
    if (!u.shares) {
      box.append(h("p.block-empty", "没有分享"));
      return sec;
    }
    box.append(loadingIndicator("正在读取分享", 36));
    api(`/shares?uid=${u.id}`)
      .then((d) => {
        box.replaceChildren(
          h(
            "ul.mini-rows",
            d.shares.slice(0, 5).map((s) => {
              const b = h("button.mini-row", { type: "button" }, h("span.mini-title", s.title), shareStateTag(s), h("span.mini-sub", `${fmtNum(s.views)} 次浏览`));
              b.addEventListener("click", () => shareSheet(s.id, b, () => go(location.hash)));
              return h("li", b);
            }),
          ),
        );
      })
      .catch((e) => {
        if (e.code !== "admin_login") box.replaceChildren(h("p.block-empty", e.message));
      });
    return sec;
  }

  function dangerBlock(u) {
    const del = h("button.btn.btn-danger-outline", { type: "button" }, icon("trash"), "删除账号");
    del.addEventListener("click", (e) => {
      const confirmField = field({ label: `输入 ${u.email} 以确认`, autocomplete: "off" });
      confirmDialog({
        title: `删除 ${u.nickname} 的账号？`,
        text: "账号、云端笔记、附件和分享会被永久删除，无法恢复。",
        confirm: "永久删除",
        danger: true,
        extra: h("div", confirmField),
        opener: e.currentTarget,
        run: async () => {
          if (confirmField.input.value.trim().toLowerCase() !== u.email.toLowerCase()) {
            setInvalid(confirmField, "邮箱不一致");
            confirmField.input.focus();
            return false;
          }
          await api("/user/delete", { id: u.id, confirm: confirmField.input.value.trim() });
          toast("账号已删除");
          if (usersList) usersList.reload();
          go("#/users");
        },
      });
    });
    return h("section.block.danger-block", { "aria-labelledby": "dz-t" }, h("h3.block-title#dz-t", "删除账号"), h("p.block-text", "连同云端数据和分享一起永久删除。"), del);
  }

  // ================= 举报 =================

  // 举报队列：左边是按分享合并的队列，右边是选中那一组的举报原文、分享内容和处理按钮；窄屏两层推入推出
  const rq = { status: "", groups: [], total: 0, page: 0, all: [], token: 0, selected: new Map(), tb: null, view: null };

  function groupReports(reports) {
    const map = new Map();
    for (const r of reports) {
      if (!map.has(r.shareId)) map.set(r.shareId, { shareId: r.shareId, title: r.exists ? r.title || "无标题" : "分享已不存在", exists: r.exists, uid: r.uid, nickname: r.nickname, email: r.email, url: r.url, ids: [], reasons: [], items: [], latest: 0 });
      const g = map.get(r.shareId);
      g.ids.push(r.id);
      g.items.push(r);
      g.latest = Math.max(g.latest, r.created);
      if (!g.reasons.includes(r.reason)) g.reasons.push(r.reason);
    }
    return [...map.values()];
  }

  const reportsHash = (id, status = rq.status) => `#/reports${id ? `/${encodeURIComponent(id)}` : ""}${status === "handled" ? "?status=handled" : ""}`;

  VIEWS.reports = (route, sameView) => {
    const m = shell.main;
    const status = route.params.status === "handled" ? "handled" : "pending";
    const fresh = !sameView || status !== rq.status || !m.querySelector(".queue");
    rq.status = status;
    if (fresh) {
      const filter = connectedGroup([["pending", "待处理"], ["handled", "已处理"]], status, "举报状态", (v) => go(reportsHash("", v)));
      setTools(filter);
      const listBox = h(".q-list-box");
      const detail = h("section.q-detail", { "aria-label": "举报详情" });
      const list = h("section.q-list", { "aria-label": "举报队列" }, listBox);
      const view = h(".queue", list, detail);
      m.replaceChildren(view);
      rq.view = view;
      rq.selected = new Map();
      rq.tb = floatingToolbar(view, clearSel, () => [...view.querySelectorAll(".q-check")]);
      loadReports(false, route.id);
    } else {
      // 宽屏从侧栏再次进入举报时不留空白详情，回到队列第一组
      let id = route.id;
      if (!id && !compact.matches && rq.groups.length) {
        id = rq.groups[0].shareId;
        history.replaceState(null, "", reportsHash(id));
      }
      placeDetail(id, true);
    }
  };

  function clearSel() {
    rq.selected.clear();
    rq.view.querySelectorAll(".q-check").forEach((c) => (c.checked = false));
    syncReportSel();
  }

  function syncReportSel() {
    const view = rq.view;
    view.querySelectorAll(".q-row").forEach((r) => r.classList.toggle("is-selected", !!r.querySelector(".q-check")?.checked));
    rq.tb.update(rq.selected.size, () => {
      const groups = [...rq.selected.values()];
      const dismiss = h("button.btn.btn-text", { type: "button" }, "忽略");
      dismiss.addEventListener("click", (e) => handleReports(groups, "dismiss", null, e.currentTarget));
      const live = groups.filter((g) => g.exists);
      const nodes = [dismiss];
      if (live.length) {
        const revoke = h("button.btn.btn-tonal", { type: "button" }, "撤销分享");
        revoke.addEventListener("click", (e) => handleReports(live, "revoke", null, e.currentTarget));
        nodes.push(revoke, banSplit(live));
      }
      return nodes;
    });
  }

  function banSplit(groups) {
    return splitButton({
      text: "撤销并封禁 7 天",
      tone: "danger",
      onMain: (b) => handleReports(groups, "revoke_ban", 7, b),
      menuLabel: "选择封禁时长",
      items: BAN_OPTIONS.map(([days, text]) => [`撤销并${text}`, (t) => handleReports(groups, "revoke_ban", days, t.closest(".split").querySelector(".split-main")), days === 0]),
    });
  }

  function handleReports(groups, action, days, opener) {
    const n = groups.length;
    const ids = groups.flatMap((g) => g.ids);
    const what = n === 1 ? `「${groups[0].title}」` : `${n} 条分享`;
    const cfg = {
      dismiss: [`忽略${what}的举报？`, "内容没有问题时选择忽略，分享保持公开。", "忽略", false],
      revoke: [`撤销${what}？`, "链接立即失效，分享者的账号不受影响。", "撤销分享", true],
      revoke_ban: [`撤销${what}并封禁分享者？`, `分享者会被封禁${DURATION[days]}${days ? "" : "，直到手动解除"}，所有设备立即下线。`, days === 0 ? "撤销并永久封禁" : `撤销并封禁 ${days} 天`, true],
    }[action];
    confirmDialog({
      title: cfg[0],
      text: cfg[1],
      confirm: cfg[2],
      danger: cfg[3],
      opener,
      run: async () => {
        const reasons = [...new Set(groups.flatMap((g) => g.reasons))].join("、");
        const r = await api("/report/handle", Object.assign({ ids, action }, action === "revoke_ban" ? { days, reason: `分享内容被举报：${reasons}`.slice(0, 100) } : {}));
        toast(`已处理 ${r.handled} 条举报`);
        // 处理完的组先收起，再读取新队列；当前看的那组被处理掉时跳到它后面那一组
        const done = new Set(groups.map((g) => g.shareId));
        const cur = parseRoute().id;
        let next = "";
        if (done.has(cur)) {
          const order = rq.groups.map((g) => g.shareId);
          const after = order.slice(order.indexOf(cur) + 1).concat(order.slice(0, order.indexOf(cur)));
          next = after.find((id) => !done.has(id)) || "";
        }
        rq.selected.clear();
        syncReportSel();
        await collapseRows([...rq.view.querySelectorAll(".q-row")].filter((r) => done.has(r.dataset.share)));
        refreshBadge();
        if (done.has(cur) && !compact.matches) history.replaceState(null, "", reportsHash(next));
        else if (done.has(cur)) history.replaceState(null, "", reportsHash(""));
        loadReports(false, done.has(cur) ? (compact.matches ? "" : next) : cur, true);
      },
    });
  }

  // 列表行收起：高度和透明度一起退场，减弱动态时直接移除
  function collapseRows(rows) {
    if (!rows.length || reducedMotion.matches) return Promise.resolve();
    rows.forEach((r) => {
      r.style.setProperty("--h", `${r.offsetHeight}px`);
      r.classList.add("is-leaving");
    });
    return new Promise((res) => setTimeout(res, 300));
  }

  async function loadReports(more, selectId, quiet) {
    const my = ++rq.token;
    const box = rq.view.querySelector(".q-list-box");
    if (!more) {
      rq.page = 0;
      rq.all = [];
      if (!quiet) box.replaceChildren(loadingBlock("正在读取举报"));
    }
    try {
      const d = await api(`/reports?${qs({ status: rq.status === "handled" ? "handled" : "", page: rq.page })}`);
      if (my !== rq.token || !box.isConnected) return;
      rq.total = d.total;
      rq.all = rq.all.concat(d.reports);
      rq.groups = groupReports(rq.all);
      if (rq.status === "pending") setBadge(d.total);
      setSub(rq.total ? `${fmtNum(rq.total)} 条举报，涉及 ${fmtNum(rq.groups.length)}${rq.all.length < rq.total ? "+" : ""} 条分享` : rq.status === "pending" ? "队列已清空" : "还没有处理记录");
      rq.view.classList.toggle("is-empty", !rq.total);
      if (!rq.total) {
        box.replaceChildren(emptyBlock(rq.status === "pending" ? "没有待处理的举报" : "还没有处理过的举报"));
        placeDetail("", false);
        return;
      }
      const foot = h(".list-foot", h("span.list-count", `已显示 ${fmtNum(rq.all.length)} / ${fmtNum(rq.total)} 条`));
      if (rq.all.length < rq.total) {
        const btn = h("button.btn.btn-tonal", { type: "button" }, "加载更多");
        btn.addEventListener("click", () => {
          rq.page += 1;
          loadReports(true, parseRoute().id);
        });
        foot.append(btn);
      }
      box.replaceChildren(h("ul.q-rows", rq.groups.map(queueRow)), foot);
      // 宽屏默认打开第一组，窄屏停在队列上
      const want = selectId && rq.groups.some((g) => g.shareId === selectId) ? selectId : compact.matches ? "" : rq.groups[0].shareId;
      if (want !== (parseRoute().id || "")) history.replaceState(null, "", reportsHash(want));
      placeDetail(want, false);
    } catch (e) {
      if (my !== rq.token || e.code === "admin_login") return;
      box.replaceChildren(errorBlock(e.message, () => loadReports(false, selectId)));
    }
  }

  function queueRow(g) {
    const pending = rq.status === "pending";
    const check = pending ? h("input.q-check", { type: "checkbox", "aria-label": `选择「${g.title}」` }) : null;
    if (check) {
      check.checked = rq.selected.has(g.shareId);
      check.addEventListener("change", () => {
        if (check.checked) rq.selected.set(g.shareId, g);
        else rq.selected.delete(g.shareId);
        syncReportSel();
      });
    }
    const shown = g.reasons.slice(0, 2);
    const link = h(
      "a.q-open",
      { href: reportsHash(g.shareId), "aria-label": `${g.title}，${g.ids.length} 条举报` },
      h("span.q-title", g.title),
      h("span.q-sub", h("span.q-who", g.exists ? g.nickname : "链接已失效"), h("span.q-when", fmtAgo(g.latest))),
      h("span.q-reasons", shown.map((r) => h("span.tag.tag-error", r)), g.reasons.length > 2 ? h("span.tag", `另 ${g.reasons.length - 2} 种`) : null),
    );
    return h(
      `li.q-row${g.exists ? "" : ".is-gone"}`,
      { "data-share": g.shareId },
      check ? h("label.sr-pick", check, h("span.rg-box", { "aria-hidden": "true" }, icon("check"))) : null,
      link,
      h("span.q-count", { "aria-hidden": "true" }, String(g.ids.length)),
    );
  }

  let detailToken = 0;
  function placeDetail(id, animate) {
    const view = rq.view;
    if (!view) return;
    const pane = view.querySelector(".q-detail");
    const had = view.classList.contains("has-detail");
    view.classList.toggle("has-detail", !!id);
    view.querySelectorAll(".q-row").forEach((r) => {
      const on = r.dataset.share === id;
      r.classList.toggle("is-current", on);
      const a = r.querySelector(".q-open");
      if (on) a.setAttribute("aria-current", "true");
      else a.removeAttribute("aria-current");
    });
    if (animate && compact.matches && had !== !!id && !reducedMotion.matches) {
      const target = id ? pane : view.querySelector(".q-list");
      target.classList.remove("push-in", "push-back");
      void target.offsetWidth;
      target.classList.add(id ? "push-in" : "push-back");
    }
    const g = rq.groups.find((x) => x.shareId === id);
    if (!g) {
      pane.replaceChildren(h(".pane-empty", h("p", rq.total ? "从队列里选一条举报" : "")));
      return;
    }
    const my = ++detailToken;
    const back = h("a.icon-btn.pane-back", { href: reportsHash(""), "aria-label": "返回举报队列" }, icon("back"));
    const pending = rq.status === "pending";
    const owner = g.exists ? h("a.qd-owner", { href: `#/users/${g.uid}` }, avatar({ id: g.uid, nickname: g.nickname }), h("span", h("span.qd-name", g.nickname), h("span.qd-mail", g.email))) : h("p.qd-gone", "分享者已删除这条分享，或链接已被撤销");
    const head = h("header.qd-head", back, h(".qd-title-wrap", h("h2.qd-title", g.title), owner), h(".qd-count", { "aria-hidden": "true" }, h("span", String(g.ids.length)), h("small", "条举报")));
    const reports = h(
      "ol.qd-reports",
      { "aria-label": "举报原文" },
      g.items.map((r) =>
        h(
          "li",
          h(".qd-r-top", h("span.tag.tag-error", r.reason), h("time.qd-time", { datetime: new Date(r.created * 1000).toISOString() }, fmtTime(r.created))),
          r.detail ? h("p.qd-detail", r.detail) : h("p.qd-detail.is-none", "没有补充说明"),
          r.action ? h("p.qd-done", `${fmtTime(r.handled)} ${REPORT_ACTION[r.action]}`) : null,
        ),
      ),
    );
    const content = h("section.qd-content", { "aria-labelledby": "qd-c-t" }, h(".qd-c-head", h("h3.block-title#qd-c-t", "分享内容")), g.exists ? loadingIndicator("正在读取分享内容", 36) : h("p.block-empty", "内容已不可访问"));
    const actions = h(".qd-actions");
    if (g.exists) actions.append(h("a.btn.btn-text", { href: g.url, target: "_blank", rel: "noopener noreferrer" }, icon("open"), "打开分享页"));
    if (pending) {
      const dismiss = h("button.btn.btn-tonal", { type: "button" }, "忽略");
      dismiss.addEventListener("click", (e) => handleReports([g], "dismiss", null, e.currentTarget));
      actions.append(dismiss);
      if (g.exists) {
        const revoke = h("button.btn.btn-tonal.is-warn", { type: "button" }, "撤销分享");
        revoke.addEventListener("click", (e) => handleReports([g], "revoke", null, e.currentTarget));
        actions.append(revoke, banSplit([g]));
      }
    }
    const article = h("article.qd", head, h(".qd-body", h("section.qd-section", { "aria-labelledby": "qd-r-t" }, h("h3.block-title#qd-r-t", "举报原文"), reports), content), actions.childElementCount ? actions : null);
    pane.replaceChildren(article);
    if (!compact.matches && animate && !reducedMotion.matches) {
      article.classList.add("is-swap");
    }
    if (g.exists) {
      api(`/share?id=${encodeURIComponent(g.shareId)}`)
        .then((d) => {
          if (my !== detailToken) return;
          const sh = d.share;
          content.replaceChildren(
            h(".qd-c-head", h("h3.block-title#qd-c-t", "分享内容"), h(".qd-c-meta", h("span", sh.kind === "page" ? "分享页" : "直链"), h("span", `${fmtNum(sh.views)} 次浏览`), h("span", sh.expires ? `有效至 ${fmtDay(sh.expires)}` : "永久有效"), sh.locked ? h("span", "有密码") : null)),
            h("pre.preview.qd-preview", sh.body || "（正文为空）"),
          );
        })
        .catch((e) => {
          if (my !== detailToken || e.code === "admin_login") return;
          content.replaceChildren(h(".qd-c-head", h("h3.block-title#qd-c-t", "分享内容")), h("p.block-empty", e.status === 404 ? "分享已不存在" : e.message));
        });
    }
  }

  // ================= 分享 =================

  function shareStateTag(s) {
    if (s.state === "gone") return h("span.tag.tag-error", "已失效");
    if (s.state === "expired") return h("span.tag", "已过期");
    return null;
  }

  VIEWS.shares = (route) => {
    const m = shell.main;
    const p = route.params;
    const uid = p.uid || "";
    const st = { q: "", filter: p.filter === "reported" ? "reported" : "all" };
    const listBox = h(".shares-box");
    const selected = new Map();
    const search = searchBox("搜索标题、链接编号或邮箱", "", (v) => {
      st.q = v;
      list.reload();
    });
    const filter = connectedGroup([["all", "全部"], ["reported", "被举报"]], st.filter, "分享筛选", (v) => {
      st.filter = v;
      list.reload();
    });
    const scope = uid ? h(".scope", h("span", `只看用户 #${uid}`), h("a.btn.btn-text", { href: `#/users/${uid}` }, "查看用户"), h("a.btn.btn-text", { href: "#/shares" }, "看全部")) : null;
    setTools(search, filter);
    const view = h(".shares.table-page", scope, listBox);
    m.replaceChildren(view);
    const tb = floatingToolbar(
      view,
      () => {
        selected.clear();
        view.querySelectorAll(".sr-check").forEach((c) => (c.checked = false));
        sync();
      },
      () => [...view.querySelectorAll(".sr-check")],
    );
    function sync() {
      view.querySelectorAll(".share-row").forEach((r) => r.classList.toggle("is-selected", r.querySelector(".sr-check").checked));
      tb.update(selected.size, () => {
        const revoke = h("button.btn.btn-danger", { type: "button" }, icon("trash"), "撤销");
        revoke.addEventListener("click", (e) =>
          confirmDialog({
            title: `撤销 ${selected.size} 条分享？`,
            text: "链接立即失效，分享者的 App 中也会移除这些分享。",
            confirm: "撤销",
            danger: true,
            opener: e.currentTarget,
            run: async () => {
              const r = await api("/share/revoke", { ids: [...selected.keys()] });
              toast(`已撤销 ${r.revoked} 条分享`);
              selected.clear();
              sync();
              list.reload();
            },
          }),
        );
        return [revoke];
      });
    }
    const list = pagedList({
      container: listBox,
      listClass: "trows",
      head: h(".thead.sh-cols", { "aria-hidden": "true" }, h("span"), h("span", "标题"), h("span", "分享者"), h("span", "状态"), h("span.num", "浏览"), h("span.num", "更新")),
      onLoaded: (d) => setSub(`${st.filter === "reported" ? "被举报的分享 " : st.q ? "搜索到 " : "共 "}${fmtNum(d.total)} 条${uid ? `（用户 #${uid}）` : ""}`),
      onError: () => setSub(""),
      emptyText: "没有符合条件的分享",
      fetchPage: async (page) => {
        selected.clear();
        if (page === 0) sync();
        const d = await api(`/shares?${qs({ q: st.q, uid, filter: st.filter === "reported" ? "reported" : "", page })}`);
        return { rows: d.shares, total: d.total };
      },
      renderRow: (s) => {
        const check = h("input.sr-check", { type: "checkbox", "aria-label": `选择「${s.title}」` });
        check.addEventListener("change", () => {
          if (check.checked) selected.set(s.id, s);
          else selected.delete(s.id);
          sync();
        });
        const open = h(
          "button.sr-open",
          { type: "button" },
          h("span.sr-title", s.locked ? icon("lock", "i i-sm") : null, h("span.sr-title-text", s.title)),
          h("span.sr-kind", h("span", s.kind === "page" ? "分享页" : "直链"), s.locked ? h("span", "有密码") : null),
        );
        open.addEventListener("click", () => shareSheet(s.id, open, list.reload));
        const state = shareStateTag(s);
        return h(
          `li.share-row.sh-cols${s.reports ? ".is-flagged" : ""}`,
          h("label.sr-pick", check, h("span.rg-box", { "aria-hidden": "true" }, icon("check"))),
          open,
          h("a.sr-owner", { href: `#/users/${s.uid}` }, s.nickname),
          h(".sr-state", state || h("span.sr-ok", "公开中"), s.reports ? h("span.tag.tag-error", `${s.reports} 条举报`) : null),
          h("span.sr-views.num", h("span.sr-cap", "浏览 "), fmtNum(s.views)),
          h("span.sr-time.num", fmtAgo(s.updated)),
        );
      },
    });
  };

  // 侧边详情面板：桌面从右侧滑入，窄屏铺满
  function sheet(title, body, actions, opener) {
    const close = h("button.icon-btn", { type: "button", "aria-label": "关闭" }, icon("close"));
    const dialog = h("dialog.sheet", { "aria-labelledby": "sheet-t" }, h(".sheet-head", close, h("h2.sheet-title#sheet-t", title)), h(".sheet-body", body), actions ? h(".sheet-actions", actions) : null);
    close.addEventListener("click", () => closeDialog(dialog));
    openDialog(dialog, opener);
    close.focus();
    return dialog;
  }

  async function shareSheet(id, opener, onChange) {
    let s;
    opener.classList.add("is-loading");
    try {
      s = (await api(`/share?id=${encodeURIComponent(id)}`)).share;
    } catch (e) {
      opener.classList.remove("is-loading");
      if (e.code === "admin_login") return;
      toast(e.message);
      if (e.status === 404 && onChange) onChange();
      return;
    }
    opener.classList.remove("is-loading");
    const facts = h(
      "dl.facts",
      h("div", h("dt", "分享者"), h("dd", h("a", { href: `#/users/${s.uid}` }, s.nickname), h("span.fact-sub", s.email))),
      h("div", h("dt", "形式"), h("dd", s.kind === "page" ? "分享页" : "纯文本直链")),
      h("div", h("dt", "浏览"), h("dd", `${fmtNum(s.views)} 次`)),
      h("div", h("dt", "有效期"), h("dd", s.expires ? `至 ${fmtTime(s.expires)}` : "永久")),
      h("div", h("dt", "访问密码"), h("dd", s.locked ? "有" : "无")),
      h("div", h("dt", "更新"), h("dd", fmtTime(s.updated))),
      s.reports ? h("div", h("dt", "举报"), h("dd", `${s.reports} 条`)) : null,
    );
    const openLink = h("a.btn.btn-text", { href: s.url, target: "_blank", rel: "noopener noreferrer" }, icon("open"), "打开分享");
    const revoke = h("button.btn.btn-danger", { type: "button" }, "撤销分享");
    const dlg = sheet(s.title, [facts, h("pre.preview", s.body || "（正文为空）")], [openLink, revoke], opener);
    dlg.querySelector(`a[href^="#/users"]`).addEventListener("click", () => closeDialog(dlg));
    revoke.addEventListener("click", (e) =>
      confirmDialog({
        title: "撤销这条分享？",
        text: "链接立即失效，分享者的 App 中也会移除这条分享。",
        confirm: "撤销",
        danger: true,
        opener: e.currentTarget,
        run: async () => {
          await api("/share/revoke", { ids: [s.id] });
          toast("分享已撤销");
          closeDialog(dlg);
          if (onChange) onChange();
          refreshBadge();
        },
      }),
    );
  }

  // ================= 云数据 =================

  VIEWS.items = (route) => {
    const m = shell.main;
    const p = route.params;
    const uid = p.uid || "";
    const st = { q: "", kind: ["note", "folder", "todo"].includes(p.kind) ? p.kind : "all", deleted: p.deleted === "1" ? "1" : p.deleted === "0" ? "0" : "all" };
    const listBox = h(".items-box");
    const search = searchBox("搜索内容或数据编号", "", (v) => {
      st.q = v;
      list.reload();
    });
    const kinds = connectedGroup([["all", "全部类型"], ["note", "笔记"], ["folder", "文件夹"], ["todo", "待办"]], st.kind, "数据类型", (v) => {
      st.kind = v;
      list.reload();
    });
    const states = connectedGroup([["all", "全部状态"], ["0", "正常"], ["1", "已删除"]], st.deleted, "数据状态", (v) => {
      st.deleted = v;
      list.reload();
    });
    const scope = uid ? h(".scope", h("span", `只看用户 #${uid}`), h("a.btn.btn-text", { href: `#/users/${uid}` }, "查看用户"), h("a.btn.btn-text", { href: "#/items" }, "看全部")) : null;
    setTools(search, kinds, states);
    m.replaceChildren(h(".items.table-page", scope, listBox));
    const list = pagedList({
      container: listBox,
      listClass: "trows",
      head: h(".thead.it-cols", { "aria-hidden": "true" }, h("span"), h("span", "内容"), h("span", "所属用户"), h("span.num", "大小"), h("span.num", "更新")),
      onLoaded: (d) => setSub(`${st.q ? "搜索到 " : "共 "}${fmtNum(d.total)} 条${st.kind === "all" ? "数据" : KIND[st.kind]}${st.deleted === "1" ? "（已删除）" : ""}${uid ? `（用户 #${uid}）` : ""}`),
      onError: () => setSub(""),
      emptyText: "没有符合条件的数据",
      fetchPage: async (page) => {
        const d = await api(`/items?${qs({ uid, q: st.q, kind: st.kind === "all" ? "" : st.kind, deleted: st.deleted === "all" ? "" : st.deleted, page })}`);
        return { rows: d.items, total: d.total };
      },
      renderRow: (it) => {
        const b = h(
          `button.item-row.it-cols${it.deleted ? ".is-deleted" : ""}`,
          { type: "button" },
          h(`span.item-kind.k-${it.kind}`, { "aria-hidden": "true" }, icon(it.kind)),
          h(".ir-main", h("span.ir-title", it.title || "无标题"), h("span.ir-kind", KIND[it.kind], it.deleted ? h("span.tag.tag-error", "已删除") : null)),
          h("span.ir-owner", `${it.nickname} #${it.uid}`),
          h("span.ir-size.num", fmtSize(it.size)),
          h("span.ir-time.num", fmtAgo(Math.floor(it.updated / 1000))),
        );
        b.addEventListener("click", () => itemSheet(it, b, list.reload));
        return h("li", b);
      },
    });
  };

  async function itemSheet(it, opener, onChange) {
    let item;
    opener.classList.add("is-loading");
    try {
      item = (await api(`/item?${qs({ uid: it.uid, kind: it.kind, id: it.id })}`)).item;
    } catch (e) {
      opener.classList.remove("is-loading");
      if (e.code !== "admin_login") toast(e.message);
      return;
    }
    opener.classList.remove("is-loading");
    const d = item.data || {};
    const facts = h(
      "dl.facts",
      h("div", h("dt", "所属用户"), h("dd", h("a", { href: `#/users/${item.uid}` }, it.nickname), h("span.fact-sub", `#${item.uid}`))),
      h("div", h("dt", "类型"), h("dd", KIND[item.kind])),
      h("div", h("dt", "编号"), h("dd.mono", item.id)),
      h("div", h("dt", "更新"), h("dd", fmtMs(item.updated))),
      h("div", h("dt", "状态"), h("dd", item.deleted ? "已删除" : "正常")),
    );
    const content = item.kind === "note" ? h("pre.preview", d.body || "（正文为空）") : null;
    const raw = h("details.raw", h("summary", "原始数据"), h("pre.preview.mono", JSON.stringify(d, null, 2)));
    const toggle = h(`button.btn.${item.deleted ? "btn-filled" : "btn-danger"}`, { type: "button" }, icon(item.deleted ? "restore" : "trash"), item.deleted ? "恢复" : "从云端删除");
    const title = item.kind === "note" ? d.title || it.title || "无标题" : it.title || "无标题";
    const dlg = sheet(title, [facts, content, raw], [toggle], opener);
    dlg.querySelector(`a[href^="#/users"]`).addEventListener("click", () => closeDialog(dlg));
    toggle.addEventListener("click", (e) =>
      confirmDialog({
        title: item.deleted ? "恢复这条数据？" : "从云端删除这条数据？",
        text: item.deleted ? "用户的设备下次同步时会重新出现这条内容。" : "用户的设备下次同步时也会删除它，之后仍可在「已删除」里恢复。",
        confirm: item.deleted ? "恢复" : "删除",
        danger: !item.deleted,
        opener: e.currentTarget,
        run: async () => {
          await api("/item/state", { uid: item.uid, kind: item.kind, id: item.id, deleted: !item.deleted });
          toast(item.deleted ? "已恢复" : "已删除");
          closeDialog(dlg);
          onChange();
        },
      }),
    );
  }

  // ================= 操作记录 =================

  const LOG_TONE = { 封禁: "danger", 删除账号: "danger", "举报：撤销并封禁": "danger", 登录失败: "warn", 撤销分享: "danger", "举报：撤销分享": "danger", 删除云端数据: "danger" };
  function logRow(l, short) {
    return h(
      `li.log.t-${LOG_TONE[l.action] || "plain"}`,
      h("time.log-time", { datetime: new Date(l.created * 1000).toISOString() }, short ? fmtAgo(l.created) : fmtClock(l.created)),
      h(".log-body", h("p.log-action", l.action, l.target ? h("span.log-target", l.target) : null), l.detail ? h("p.log-detail", l.detail) : null),
      short ? null : h("span.log-ip", l.ip),
    );
  }

  VIEWS.logs = () => {
    const m = shell.main;
    const box = h(".logs-box");
    m.replaceChildren(h(".logs", box));
    let lastDay = "";
    pagedList({
      container: box,
      listClass: "timeline",
      listTag: "ol",
      emptyText: "还没有操作记录",
      onLoaded: (d) => setSub(`共 ${fmtNum(d.total)} 条`),
      onError: () => setSub(""),
      fetchPage: async (page) => {
        if (page === 0) lastDay = "";
        const d = await api(`/logs?page=${page}`);
        return { rows: d.logs, total: d.total };
      },
      renderRow: (l) => {
        const day = fmtDay(l.created);
        const frag = document.createDocumentFragment();
        if (day !== lastDay) {
          lastDay = day;
          const d = new Date(l.created * 1000);
          frag.append(h("li.log-day", { role: "presentation" }, h("h2", day === fmtDay(Date.now() / 1000) ? "今天" : day), h("span.log-week", `星期${WEEK[d.getDay()]}`)));
        }
        frag.append(logRow(l, false));
        return frag;
      },
    });
  };


  // ================= 设置 =================

  const MODE_OPTIONS = [
    ["system", "跟随系统"],
    ["light", "浅色"],
    ["dark", "深色"],
  ];

  // 主题预览：一张缩小的“概览页”，构图与真实页面一一对应——左侧导航栏、标题、值班区（九瓣饼干 + 两行字）、
  // 四个读数拼成的一组卡片、注册柱形图；颜色全部取该主题的角色色，看到的就是切过去之后的样子
  const MK_BARS = [0.45, 0.2, 0.7, 0.35, 1, 0.55, 0.8];
  function mockup(vars) {
    const el = h(
      ".mock",
      { "aria-hidden": "true" },
      h(".mk-rail", h(".mk-logo"), h(".mk-nav.on"), h(".mk-nav"), h(".mk-nav"), h(".mk-nav")),
      h(".mk-body",
        h(".mk-title"),
        h(".mk-duty", h(".mk-cookie"), h(".mk-lines", h(".mk-line"), h(".mk-line.short"))),
        h(".mk-tiles", h(".mk-t.t-primary"), h(".mk-t"), h(".mk-t"), h(".mk-t")),
        h(".mk-chart", MK_BARS.map((v, i) => h(`.mk-bar${i === MK_BARS.length - 1 ? ".today" : ""}`, { style: `--v:${v}` }))),
      ),
    );
    for (const [k, v] of Object.entries(vars)) el.style.setProperty(k, v);
    return el;
  }

  // 切换主题时让主要色彩角色平滑过渡，过渡结束后撤掉，平时改颜色不拖慢
  let themeAnimTimer = 0;
  function changeTheme(patch) {
    const root = document.documentElement;
    if (!reducedMotion.matches) {
      root.classList.add("theme-anim");
      clearTimeout(themeAnimTimer);
      themeAnimTimer = setTimeout(() => root.classList.remove("theme-anim"), 700);
    }
    MjTheme.set(patch);
  }

  VIEWS.settings = () => {
    const m = shell.main;
    const T = window.MjTheme;

    const modeCards = MODE_OPTIONS.map(([value, label]) => {
      const b = h("button.mode-card", { type: "button", role: "radio", "data-value": value, "aria-label": label }, h(".mode-frame"), h("span.mode-label", { "aria-hidden": "true" }, label));
      b.addEventListener("click", () => changeTheme({ mode: value }));
      return b;
    });
    const modeGroup = h(".mode-cards", { role: "radiogroup", "aria-labelledby": "set-mode-t" }, modeCards);

    const swatches = T.ACCENTS.map((a) => {
      const b = h(
        "button.swatch",
        { type: "button", role: "radio", "data-value": a.id, "aria-label": a.name },
        h("span.swatch-shape", { "aria-hidden": "true" }, h("span.swatch-disc", h("span.sw-p"), h("span.sw-s"), h("span.sw-t"))),
        h("span.swatch-name", { "aria-hidden": "true" }, a.name),
      );
      b.addEventListener("click", () => changeTheme({ accent: a.id }));
      return b;
    });
    const swatchGroup = h(".swatches", { role: "radiogroup", "aria-labelledby": "set-accent-t" }, swatches);

    // 单选组的方向键：在组内移动并立即选中，和系统单选按钮一致
    function arrowKeys(group, buttons, pick) {
      group.addEventListener("keydown", (e) => {
        const i = buttons.indexOf(document.activeElement);
        if (i < 0) return;
        let j = -1;
        if (e.key === "ArrowRight" || e.key === "ArrowDown") j = (i + 1) % buttons.length;
        else if (e.key === "ArrowLeft" || e.key === "ArrowUp") j = (i - 1 + buttons.length) % buttons.length;
        if (j < 0) return;
        e.preventDefault();
        buttons[j].focus();
        pick(buttons[j].dataset.value);
      });
    }
    arrowKeys(modeGroup, modeCards, (v) => changeTheme({ mode: v }));
    arrowKeys(swatchGroup, swatches, (v) => changeTheme({ accent: v }));

    function paint() {
      const st = T.get();
      const accent = T.ACCENTS.find((a) => a.id === st.accent) || T.ACCENTS[0];
      const light = T.scheme(accent, false);
      const dark = T.scheme(accent, true);
      modeCards.forEach((b) => {
        const on = b.dataset.value === st.mode;
        b.setAttribute("aria-checked", String(on));
        b.tabIndex = on ? 0 : -1;
        const frame = b.querySelector(".mode-frame");
        const v = b.dataset.value;
        frame.replaceChildren(v === "dark" ? mockup(dark) : mockup(light));
        if (v === "system") frame.append(h(".mode-split", mockup(dark)));
      });
      const darkNow = T.isDark();
      swatches.forEach((b) => {
        const on = b.dataset.value === st.accent;
        b.setAttribute("aria-checked", String(on));
        b.tabIndex = on ? 0 : -1;
        const sch = T.scheme(T.ACCENTS.find((a) => a.id === b.dataset.value), darkNow);
        const shape = b.querySelector(".swatch-shape");
        shape.style.setProperty("--sw-p", sch["--primary"]);
        shape.style.setProperty("--sw-s", sch["--secondary-container"]);
        shape.style.setProperty("--sw-t", sch["--tertiary-container"]);
        shape.style.setProperty("--sw-on", sch["--on-primary"]);
      });
    }
    paint();
    T.onChange(() => {
      if (modeGroup.isConnected) paint();
    });

    const appearance = h(
      "section.set-block",
      { "aria-labelledby": "set-look-t" },
      h("h2.set-title#set-look-t", "外观"),
      h("h3.set-sub#set-mode-t", "主题模式"),
      modeGroup,
      h("h3.set-sub#set-accent-t", "主题色"),
      swatchGroup,
    );

    const logout = h("button.btn.btn-tonal", { type: "button" }, icon("logout"), "退出登录");
    logout.addEventListener("click", doLogout);
    const name = shell.user || "管理员";
    const account = h(
      "section.set-block.set-account",
      { "aria-labelledby": "set-acc-t" },
      h("h2.set-title#set-acc-t", "账号"),
      h(".acc-row", h("span.avatar.avatar-lg", { "aria-hidden": "true" }, [...name][0].toUpperCase()), h("p.acc-name", name), logout),
    );
    setSub("外观只保存在这台设备的浏览器里");
    m.replaceChildren(h(".settings", appearance, account));
  };

  // 宽窄屏切换时，详情页的返回按钮和列表的显示随之变化，由样式处理；这里只关闭浮层
  compact.addEventListener("change", () => closeMenu(false));

  start();
})();
