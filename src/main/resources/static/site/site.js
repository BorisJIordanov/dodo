import { drawScene } from "/site/scene.js";
import { showLots } from "/site/lots.js";

drawScene(document.querySelector("#scene"), [...document.querySelectorAll("#scene-steps li")]);
showLots(document.querySelector("#lots"), document.querySelector("#places-note"));
