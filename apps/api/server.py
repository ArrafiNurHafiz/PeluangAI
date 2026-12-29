from agent_api import router as agent_router
from extraction import router as extraction_router
from main import app
from overview import router as overview_router
from production import router as production_router
from recovery import router as recovery_router
from strategies import router as strategies_router
from trust import router as trust_router
from planning import router as planning_router
from profiles import router as profiles_router
from requests_api import router as requests_router

app.include_router(profiles_router)
app.include_router(requests_router)
app.include_router(planning_router)
app.include_router(agent_router)
app.include_router(extraction_router)
app.include_router(overview_router)
app.include_router(production_router)
app.include_router(recovery_router)
app.include_router(strategies_router)
app.include_router(trust_router)
