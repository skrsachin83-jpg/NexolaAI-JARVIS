import {handleFridayBusinessAuth,authorizeFridayBusinessSession} from "./friday-business-auth.js";
import {handleFridayBusinessRequest} from "./friday-business-bridge.js";
function json(data,status,cors){return new Response(JSON.stringify(data),{status,headers:{"content-type":"application/json; charset=utf-8","cache-control":"no-store","x-content-type-options":"nosniff",...cors}});}
export async function handleFridayBusinessRoutes(request,env,cors={}) {
  const url=new URL(request.url);
  const origin=request.headers.get("Origin")||"";
  const allowed=String(env.ALLOWED_ORIGINS||"").split(",").map(value=>value.trim()).filter(Boolean);
  if(origin&&!allowed.includes(origin))return json({ok:false,error:"Origin not allowed."},403,cors);
  if(url.pathname==="/business/auth")return handleFridayBusinessAuth(request,env,cors);
  if(url.pathname.startsWith("/business/v1/")){
    if(!["GET","POST","PUT","PATCH"].includes(request.method.toUpperCase()))return json({ok:false,error:"Method not allowed."},405,cors);
    return handleFridayBusinessRequest(request,env,authorizeFridayBusinessSession,cors);
  }
  return null;
}
