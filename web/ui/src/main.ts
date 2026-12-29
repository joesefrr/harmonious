import { mount } from "svelte";
import App from "./App.svelte";
import "./app.css";
import "./music.css";

mount(App, { target: document.getElementById("app")! });
