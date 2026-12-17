/**
 * SANDAR COLLECTION business API bridge for Friday.
 * Invoke only through the authenticated Friday business router.
 * SANDAR_API_KEY remains a Worker secret.
 */
const HEADERS = { "content-type":"application/json; charset=utf-8", "cache-control":"no-store", "x-content-type-options":"nosniff" };
const READ = new Set(["ping","products","product","categories","orders","order"]);
const WRITE = new Set(["stock","product","order_status"]);
function json(data,status=200,cors={}) { return new Response(JSON.stringify(data),{status,headers:{...HEADERS,...cors}}); }
function fail(message,status=400,cors={}) { return json({ok:false,error:message},status,cors); }
function validId(value) { return /^\d{1,10}$/.test(String(value ?? "")); }
function cleanQuery(source,allowed) { const out=new URLSearchParams(); for(const key of allowed){const value=source.get(key);if(value!==null&&value!=="")out.set(key,value.slice(0,160));} return out; }

export async function handleFridayBusinessRequest(request,env,authorizeUser,cors={}) {
  const reject=(message,status=400)=>fail(message,status,cors);
  const respond=(data,status=200)=>json(data,status,cors);
  if(typeof authorizeUser!=="function")return reject("Business authorization is not configured.",503);
  let authorized=false;
  try{authorized=await authorizeUser(request,env);}catch{return reject("Business authorization failed.",401);}
  if(!authorized)return reject("Unauthorized.",401);
  if(!env.SANDAR_API_BASE||!env.SANDAR_API_KEY)return reject("SANDAR API secrets are not configured.",503);

  const incoming=new URL(request.url);
  const route=incoming.pathname.replace(/^\/business\/v1\/?/,"").split("/")[0];
  const method=request.method.toUpperCase();
  if(!READ.has(route)&&!WRITE.has(route))return reject("Unsupported business action.",404);
  const writing=method!=="GET";
  if(writing&&!WRITE.has(route))return reject("Method not allowed.",405);
  if(!writing&&!READ.has(route))return reject("Method not allowed.",405);
  if(writing&&!["POST","PUT","PATCH"].includes(method))return reject("Method not allowed.",405);

  const upstream=new URL(env.SANDAR_API_BASE);
  upstream.searchParams.set("r",route);
  let body;
  if(method==="GET"){
    const allowed=route==="products"?["page","per","q","category","stock","visible"]:
      route==="product"||route==="order"?["id","sku"]:
      route==="orders"?["page","per","status","pay","country","from","to","items"]:[];
    const query=cleanQuery(incoming.searchParams,allowed);
    for(const [key,value] of query)upstream.searchParams.set(key,value);
    if((route==="product"||route==="order")&&!validId(incoming.searchParams.get("id"))&&
      !(route==="product"&&/^[A-Za-z0-9_-]{1,80}$/.test(incoming.searchParams.get("sku")||""))) {
      return reject("A valid product id/SKU or order id is required.");
    }
  } else {
    if(!(request.headers.get("content-type")||"").toLowerCase().includes("application/json"))return reject("Send JSON content.",415);
    let input;
    try{const raw=await request.text();if(raw.length>32768)return reject("Request body is too large.",413);input=JSON.parse(raw);}
    catch{return reject("Invalid JSON body.");}
    if(!input||typeof input!=="object"||Array.isArray(input))return reject("JSON object required.");
    if(input.confirmed!==true)return reject("Confirmation required before changing the store.",409);
    delete input.confirmed;
    if(route==="stock"){
      if((!validId(input.id)&&!/^[A-Za-z0-9_-]{1,80}$/.test(String(input.sku||"")))||
        (!(Number.isInteger(input.stock)&&input.stock>=0)&&!Number.isInteger(input.delta))) {
        return reject("Stock update needs a product id/SKU and non-negative stock or integer delta.");
      }
    } else if(route==="order_status"){
      const nextStatus = typeof input.status === "string" ? input.status : input.order_status;
      if(!validId(input.id)||!["new","confirmed","shipped","delivered","cancelled"].includes(nextStatus))return reject("Invalid order status update.");
      input.status = nextStatus;
      delete input.order_status;
    } else if(route==="product"){
      if(typeof input.name!=="string"||!input.name.trim()||!Number.isFinite(Number(input.price))||Number(input.price)<=0)return reject("Product name and a valid positive price are required.");
    }
    body=JSON.stringify(input);
  }

  let response;
  try{
    response=await fetch(upstream,{
      method:method==="PATCH"?"PATCH":method,
      headers:{"x-api-key":env.SANDAR_API_KEY,...(body?{"content-type":"application/json"}:{}),accept:"application/json"},
      body,signal:AbortSignal.timeout(12000)
    });
  }catch{return reject("SANDAR website API is unreachable.",502);}
  let data;
  try{data=await response.json();}catch{return reject("SANDAR API returned an invalid response.",502);}
  if(!response.ok)return respond({ok:false,error:typeof data.error==="string"?data.error.slice(0,240):"SANDAR API request failed."},response.status);
  return respond(data,response.status);
}
